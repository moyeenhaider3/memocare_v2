package com.example.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.*
import com.example.analytics.MemoCareAnalytics
import com.example.analytics.SubscriptionEventType
import com.example.data.AppDatabase
import com.example.data.ReminderRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class SubscriptionTier(val wireValue: String) {
    TRIAL("trial"),
    GOLD("gold"),
    FREE("free")
}

data class BillingEntitlementState(
    val tier: SubscriptionTier = SubscriptionTier.TRIAL,
    val isSubscribed: Boolean = false,
    val trialStartedAtMillis: Long = 0L,
    val trialEndsAtMillis: Long = 0L,
    val daysRemainingInTrial: Int = 30,
    val localizedRecurringPrice: String = "$4.99 / month",
    val billingAvailable: Boolean = false,
    val statusMessage: String? = null
) {
    /** Cloud-costly features (Cloud Function push dispatches, multi-patient cloud tools) are unlocked during 30-day trial or Gold. */
    val hasCloudGoldAccess: Boolean
        get() = isSubscribed || tier == SubscriptionTier.GOLD || (tier == SubscriptionTier.TRIAL && daysRemainingInTrial > 0)

    /** True during the final 7 days of the free trial to give clear advance notice. */
    val isTrialEndingSoon: Boolean
        get() = !isSubscribed && tier == SubscriptionTier.TRIAL && daysRemainingInTrial in 1..7

    val isTrialExpired: Boolean
        get() = !isSubscribed && tier == SubscriptionTier.FREE
}

class BillingManager private constructor(private val context: Context) {

    private val database = AppDatabase.getDatabase(context)
    private val repository = ReminderRepository(database.reminderDao(), context)

    private val _isSubscribed = MutableStateFlow(false)
    val isSubscribed: StateFlow<Boolean> = _isSubscribed.asStateFlow()

    private val _productDetails = MutableStateFlow<ProductDetails?>(null)
    val productDetails: StateFlow<ProductDetails?> = _productDetails.asStateFlow()

    private val _entitlement = MutableStateFlow(BillingEntitlementState())
    val entitlement: StateFlow<BillingEntitlementState> = _entitlement.asStateFlow()

    private var billingClient: BillingClient? = null
    private val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    init {
        val now = System.currentTimeMillis()
        var trialStart = repository.getPrefString(KEY_TRIAL_START_MS, "0").toLongOrNull() ?: 0L
        if (trialStart <= 0L) {
            trialStart = now
            repository.editPrefs { putString(KEY_TRIAL_START_MS, trialStart.toString()) }
        }
        val cachedSub = repository.getPrefBoolean("premium_subscribed", false)
        _isSubscribed.value = cachedSub
        recomputeEntitlement(isSub = cachedSub, billingReady = false)
        initializeBillingClient()
    }

    private fun recomputeEntitlement(
        isSub: Boolean = _isSubscribed.value,
        billingReady: Boolean = _entitlement.value.billingAvailable,
        message: String? = _entitlement.value.statusMessage
    ) {
        val now = System.currentTimeMillis()
        val trialStart = repository.getPrefString(KEY_TRIAL_START_MS, now.toString()).toLongOrNull() ?: now
        val trialEnd = trialStart + TRIAL_DURATION_MILLIS
        val remainingMs = (trialEnd - now).coerceAtLeast(0L)
        val remainingDays = if (remainingMs == 0L) 0 else ((remainingMs + DAY_MILLIS - 1L) / DAY_MILLIS).toInt()

        val tier = when {
            isSub -> SubscriptionTier.GOLD
            remainingDays > 0 -> SubscriptionTier.TRIAL
            else -> SubscriptionTier.FREE
        }

        val localizedPrice = extractRecurringPrice(_productDetails.value) ?: DEFAULT_PRICE_DISPLAY

        _entitlement.value = BillingEntitlementState(
            tier = tier,
            isSubscribed = isSub,
            trialStartedAtMillis = trialStart,
            trialEndsAtMillis = trialEnd,
            daysRemainingInTrial = remainingDays,
            localizedRecurringPrice = localizedPrice,
            billingAvailable = billingReady,
            statusMessage = message
        )

        // Sync tier to Firestore user profile AND connected Care Circles so Cloud Functions
        // and the patient's Today screen both know when caregiver missed-dose alerts are ending/paused.
        coroutineScope.launch(Dispatchers.IO) {
            if (repository.firestoreRepo.currentUserIdOrNull() != null) {
                repository.firestoreRepo.updateUserPreferences(
                    subscriptionTier = tier.wireValue,
                    trialEndsAtMillis = trialEnd
                )
                repository.firestoreRepo.syncCaregiverAlertStatusToCircles(
                    tier = tier.wireValue,
                    trialEndsAtMillis = trialEnd
                )
            }
        }
    }

    private fun extractRecurringPrice(details: ProductDetails?): String? {
        val offers = details?.subscriptionOfferDetails ?: return null
        val phases = offers.flatMap { it.pricingPhases.pricingPhaseList }
        val paidPhase = phases.lastOrNull { it.priceAmountMicros > 0L } ?: return null
        val period = when (paidPhase.billingPeriod) {
            "P1M" -> "month"
            "P1Y" -> "year"
            "P1W" -> "week"
            else -> "billing period"
        }
        return "${paidPhase.formattedPrice} / $period"
    }

    private fun initializeBillingClient() {
        try {
            val pendingPurchasesParams = PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()

            billingClient = BillingClient.newBuilder(context)
                .setListener { billingResult, purchases ->
                    handlePurchasesUpdated(billingResult, purchases)
                }
                .enablePendingPurchases(pendingPurchasesParams)
                .enableAutoServiceReconnection()
                .build()

            connectToPlayBilling()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize BillingClient", e)
        }
    }

    private fun connectToPlayBilling() {
        try {
            billingClient?.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(billingResult: BillingResult) {
                    if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                        recomputeEntitlement(billingReady = true)
                        querySubscribedPurchases()
                        queryProductPlans()
                    } else if (billingResult.responseCode == BillingClient.BillingResponseCode.BILLING_UNAVAILABLE) {
                        Log.w(TAG, "Play Billing unavailable on device: ${billingResult.debugMessage}")
                        recomputeEntitlement(billingReady = false)
                    } else {
                        Log.w(TAG, "Billing setup failed (${billingResult.responseCode}): ${billingResult.debugMessage}")
                        recomputeEntitlement(billingReady = false)
                    }
                }

                override fun onBillingServiceDisconnected() {
                    recomputeEntitlement(billingReady = false)
                }
            })
        } catch (e: Exception) {
            Log.e(TAG, "Failed startConnection", e)
        }
    }

    private fun handlePurchasesUpdated(billingResult: BillingResult, purchases: List<Purchase>?) {
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                purchases?.forEach { purchase ->
                    if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                        acknowledgePurchaseIfNeeded(purchase)
                    }
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                recomputeEntitlement(message = "Purchase canceled. Your existing alarms continue working normally.")
            }
            BillingClient.BillingResponseCode.BILLING_UNAVAILABLE -> {
                recomputeEntitlement(
                    message = "Google Play Billing is unavailable on this device right now. Your existing alarms continue working normally."
                )
            }
            else -> {
                recomputeEntitlement(
                    message = "Google Play Billing could not complete the request (${billingResult.debugMessage}). Your alarms are unaffected."
                )
            }
        }
    }

    private fun acknowledgePurchaseIfNeeded(purchase: Purchase) {
        if (!purchase.isAcknowledged) {
            val acknowledgeParams = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken)
                .build()
            billingClient?.acknowledgePurchase(acknowledgeParams) { billingResult ->
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    updateSubscriptionState(true)
                    MemoCareAnalytics.trackSubscription(context, SubscriptionEventType.SUBSCRIPTION_ACTIVE)
                }
            }
        } else {
            updateSubscriptionState(true)
            MemoCareAnalytics.trackSubscription(context, SubscriptionEventType.SUBSCRIPTION_ACTIVE)
        }
    }

    fun updateSubscriptionState(active: Boolean, statusMessage: String? = null) {
        _isSubscribed.value = active
        repository.editPrefs { putBoolean("premium_subscribed", active) }
        recomputeEntitlement(isSub = active, message = statusMessage)
    }

    fun clearStatusMessage() {
        recomputeEntitlement(message = null)
    }

    /**
     * Strictly verifies existing purchases with Google Play Billing; never grants premium
     * unless an active PURCHASED subscription is confirmed.
     */
    fun restorePurchases(onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        val client = billingClient
        if (client == null || !client.isReady) {
            val msg = "Google Play Billing is unavailable right now. Please check your connection and try again."
            recomputeEntitlement(message = msg)
            onResult(false, msg)
            return
        }
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        client.queryPurchasesAsync(params) { billingResult, purchases ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                val activeSub = purchases.any { purchase ->
                    purchase.purchaseState == Purchase.PurchaseState.PURCHASED &&
                        purchase.products.contains(PRODUCT_PREMIUM_MONTHLY)
                }
                val msg = if (activeSub) {
                    "MemoCare Gold subscription restored."
                } else {
                    "No active MemoCare Gold subscription found on this Google Play account."
                }
                updateSubscriptionState(activeSub, msg)
                onResult(activeSub, msg)
            } else {
                val msg = "Could not check Play Store purchases. Please try again."
                recomputeEntitlement(message = msg)
                onResult(false, msg)
            }
        }
    }

    private fun querySubscribedPurchases() {
        val client = billingClient ?: return
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        client.queryPurchasesAsync(params) { billingResult, purchases ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                val activeSub = purchases.any { purchase ->
                    purchase.purchaseState == Purchase.PurchaseState.PURCHASED &&
                        purchase.products.contains(PRODUCT_PREMIUM_MONTHLY)
                }
                updateSubscriptionState(activeSub)
            }
        }
    }

    private fun queryProductPlans() {
        val client = billingClient ?: return
        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_PREMIUM_MONTHLY)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        )
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        client.queryProductDetailsAsync(params) { billingResult, result ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                val details = result.productDetailsList.firstOrNull { it.productId == PRODUCT_PREMIUM_MONTHLY }
                _productDetails.value = details
                recomputeEntitlement(billingReady = details != null)
            }
        }
    }

    fun purchaseSubscription(activity: Activity) {
        val details = _productDetails.value
        val client = billingClient

        if (client != null && client.isReady && details != null) {
            val offerToken = details.subscriptionOfferDetails?.firstOrNull()?.offerToken ?: ""
            val flowParams = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(
                    listOf(
                        BillingFlowParams.ProductDetailsParams.newBuilder()
                            .setProductDetails(details)
                            .setOfferToken(offerToken)
                            .build()
                    )
                )
                .build()
            MemoCareAnalytics.trackSubscription(context, SubscriptionEventType.TRIAL_STARTED)
            client.launchBillingFlow(activity, flowParams)
        } else {
            recomputeEntitlement(
                message = "Google Play checkout is not available on this build yet. Your 30-day free trial and all on-device alarms remain active."
            )
        }
    }

    internal fun setEntitlementForTesting(state: BillingEntitlementState) {
        _isSubscribed.value = state.isSubscribed
        _entitlement.value = state
    }

    companion object {
        private const val TAG = "BillingManager"
        const val PRODUCT_PREMIUM_MONTHLY = "sub_premium_monthly"
        private const val KEY_TRIAL_START_MS = "memocare_trial_start_ms"
        private const val DAY_MILLIS = 24L * 60L * 60L * 1000L
        private const val TRIAL_DURATION_MILLIS = 30L * DAY_MILLIS
        private const val DEFAULT_PRICE_DISPLAY = "$4.99 / month"

        @Volatile
        private var INSTANCE: BillingManager? = null

        fun getInstance(context: Context): BillingManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: BillingManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
