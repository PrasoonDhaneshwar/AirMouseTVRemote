package com.prasoon.airmousetv.data.repository

import android.app.Activity
import android.content.Context
import android.util.Base64
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.prasoon.airmousetv.data.api.POINTER_PRODUCT_ID
import com.prasoon.airmousetv.data.api.isSignedByPlay
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "PointerBilling"

/**
 * The app's licence key from Play Console (Monetize with Play, Monetization setup), in Base64.
 * Public, not a secret. Purchases are checked against it once it is filled in; while it is empty
 * (before the app exists in Play Console) they are trusted as Play reports them.
 */
private const val PLAY_LICENSE_KEY = ""

/**
 * What Google Play has said about the pointer unlock. [price] is Play's own text for the user's
 * country (₹, €, R$...), null until Play has answered. [owned] is null until a purchase check has
 * succeeded, so "not known yet" is never mistaken for "not bought".
 */
data class PointerBillingState(
    val price: String? = null,
    val owned: Boolean? = null,
    val pending: Boolean = false,
)

/** Things that happened which the user should hear about once. */
enum class PointerBillingEvent { BOUGHT, PENDING, RESTORED, NOTHING_TO_RESTORE, PLAY_UNAVAILABLE, FAILED }

/**
 * The one-time pointer unlock through Google Play Billing. No server: the purchase is checked with
 * Play on the phone at start-up and after each purchase, which is enough for a single unlock.
 * Play Pass subscribers get the product without paying and show up here as owners, so Play Pass
 * needs nothing of its own.
 *
 * Purchases only work in a build installed from a Play testing track; a sideloaded build connects
 * but gets no product, which the unlock sheet shows as "Waiting for Google Play".
 */
@Singleton
class PointerBilling @Inject constructor(
    @ApplicationContext context: Context
) : PurchasesUpdatedListener {

    private val _state = MutableStateFlow(PointerBillingState())
    val state: StateFlow<PointerBillingState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<PointerBillingEvent>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val events: SharedFlow<PointerBillingEvent> = _events.asSharedFlow()

    private var product: ProductDetails? = null
    private var started = false

    /** True once Play's service has answered the first connection; queries before that would only fail. */
    private var connected = false

    /** True while a Restore tapped before Play connected waits for the connection to report back. */
    private var restoreWaiting = false

    private val client: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        // Calls made after Play's service went away reconnect by themselves
        .enableAutoServiceReconnection()
        .build()

    /** Connects to Play once, then asks for the price and for an earlier purchase. Safe to call again. */
    fun start() {
        if (started) return
        started = true
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    connected = true
                    loadProduct()
                    checkPurchases(reportTo = if (restoreWaiting) ::restoreOutcome else null)
                } else {
                    Log.w(TAG, "Billing setup failed: ${result.responseCode} ${result.debugMessage}")
                    // Allow another try the next time the app asks, for a Play Store that was being updated
                    started = false
                    if (restoreWaiting) _events.tryEmit(PointerBillingEvent.PLAY_UNAVAILABLE)
                }
                restoreWaiting = false
            }

            override fun onBillingServiceDisconnected() {
                // Reconnection is automatic (enableAutoServiceReconnection)
            }
        })
    }

    /**
     * Asks Play again, quietly, when the app comes back to the front: a promo code redeemed in the
     * Play Store, or a pending payment completed, while the app was in the background shows up
     * here. Also fetches the price if it didn't load before (no network at start-up).
     */
    fun refresh() {
        if (!connected) return start()
        checkPurchases(reportTo = null)
        if (product == null) loadProduct()
    }

    /** Opens Google Play's purchase dialog. Does nothing until Play has sent the product. */
    fun buy(activity: Activity) {
        val details = product ?: run {
            _events.tryEmit(PointerBillingEvent.PLAY_UNAVAILABLE)
            loadProduct()
            return
        }
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(details).build()))
            .build()
        val result = client.launchBillingFlow(activity, params)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            Log.w(TAG, "Purchase dialog didn't open: ${result.responseCode} ${result.debugMessage}")
            _events.tryEmit(PointerBillingEvent.FAILED)
        }
    }

    /**
     * Asks Play again for a purchase made on this Google account, and reports what it found. Before
     * Play has connected the check waits for the connection, instead of failing at once.
     */
    fun restore() {
        if (!connected) {
            restoreWaiting = true
            start()
            return
        }
        checkPurchases(reportTo = ::restoreOutcome)
    }

    private fun restoreOutcome(found: Boolean) = if (found) PointerBillingEvent.RESTORED else PointerBillingEvent.NOTHING_TO_RESTORE

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> handle(purchases.orEmpty(), fromPurchase = true)
            // Bought earlier on this account (or on another phone): Play is the one to ask
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> checkPurchases(reportTo = { PointerBillingEvent.RESTORED })
            BillingClient.BillingResponseCode.USER_CANCELED -> Unit
            else -> {
                Log.w(TAG, "Purchase failed: ${result.responseCode} ${result.debugMessage}")
                _events.tryEmit(PointerBillingEvent.FAILED)
            }
        }
    }

    private fun loadProduct() {
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(POINTER_PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build()
                )
            )
            .build()
        client.queryProductDetailsAsync(params) { result, details ->
            val found = details.productDetailsList.firstOrNull { it.productId == POINTER_PRODUCT_ID }
            if (result.responseCode != BillingClient.BillingResponseCode.OK || found == null) {
                Log.w(TAG, "No pointer product from Play: ${result.responseCode} ${result.debugMessage}")
                return@queryProductDetailsAsync
            }
            product = found
            _state.update { it.copy(price = found.oneTimePurchaseOfferDetails?.formattedPrice) }
        }
    }

    /** Asks Play which purchases this account holds. [reportTo] turns the outcome into an event, for a restore. */
    private fun checkPurchases(reportTo: ((Boolean) -> PointerBillingEvent)?) {
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
        client.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                Log.w(TAG, "Purchase check failed: ${result.responseCode} ${result.debugMessage}")
                if (reportTo != null) _events.tryEmit(PointerBillingEvent.PLAY_UNAVAILABLE)
                return@queryPurchasesAsync
            }
            val owned = handle(purchases, fromPurchase = false)
            if (reportTo != null) _events.tryEmit(reportTo(owned))
        }
    }

    /**
     * Applies the purchases Play reported. A purchase Play hasn't confirmed yet (paid in cash at a
     * shop, for example) unlocks nothing until it has. Returns true if the pointer is owned.
     */
    private fun handle(purchases: List<Purchase>, fromPurchase: Boolean): Boolean {
        val ours = purchases.filter { POINTER_PRODUCT_ID in it.products && isGenuine(it) }
        val bought = ours.firstOrNull { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        val pending = bought == null && ours.any { it.purchaseState == Purchase.PurchaseState.PENDING }
        // Play refunds a purchase that isn't acknowledged within three days
        if (bought != null && !bought.isAcknowledged) acknowledge(bought)
        val before = _state.value.owned
        _state.update { it.copy(owned = bought != null, pending = pending) }
        when {
            // Bought in the app, or since the last check (a promo code redeemed in the Play Store, a
            // pending payment that went through). Not at start-up, when "not known yet" turns into "owned"
            bought != null && before != true && (fromPurchase || before == false) -> _events.tryEmit(PointerBillingEvent.BOUGHT)
            fromPurchase && pending -> _events.tryEmit(PointerBillingEvent.PENDING)
        }
        return bought != null
    }

    /** True if Play signed [purchase], or if there is no licence key yet to check it with. */
    private fun isGenuine(purchase: Purchase): Boolean {
        if (PLAY_LICENSE_KEY.isEmpty()) return true
        val genuine = try {
            isSignedByPlay(Base64.decode(PLAY_LICENSE_KEY, Base64.DEFAULT), purchase.originalJson, Base64.decode(purchase.signature, Base64.DEFAULT))
        } catch (e: IllegalArgumentException) {
            false
        }
        if (!genuine) Log.w(TAG, "Ignored a purchase without a valid Play signature")
        return genuine
    }

    private fun acknowledge(purchase: Purchase) {
        val params = AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
        client.acknowledgePurchase(params) { result ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                // Tried again at the next start-up, which checks purchases again
                Log.w(TAG, "Acknowledge failed: ${result.responseCode} ${result.debugMessage}")
            }
        }
    }
}
