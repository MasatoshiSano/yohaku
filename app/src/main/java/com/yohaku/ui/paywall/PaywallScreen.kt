package com.yohaku.ui.paywall

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yohaku.AppGraph
import com.yohaku.R
import com.yohaku.data.PurchaseResult
import com.yohaku.ui.theme.Spacing
import kotlinx.coroutines.launch

/** ContextからActivityを辿る(課金起動に必要)。 */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** 価格の取得状態。Playから取れるまで購入導線は出さない(Playポリシー)。 */
private sealed interface PriceState {
    data object Loading : PriceState
    data class Available(val label: String) : PriceState
    data object Unavailable : PriceState
}

/**
 * ペイウォール(ADR-0001)。
 *
 * いまのProは機能の解除ではなく「支援」+「今後追加されるPro機能への永久アクセス」。
 * 現時点で解除される機能が無いことを明示する — 審査上の要請であると同時に、
 * このアプリのトーンとして正しい。ダークパターン禁止。
 */
@Composable
fun PaywallScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isPro by AppGraph.billing.isPro.collectAsState(initial = false)

    var busy by remember { mutableStateOf(false) }
    var price by remember { mutableStateOf<PriceState>(PriceState.Loading) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val label = runCatching { AppGraph.billing.priceLabel() }.getOrNull()
        price = if (label != null) PriceState.Available(label) else PriceState.Unavailable
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .verticalScroll(rememberScrollState())
            .padding(Spacing.screen),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(48.dp))
        Text(
            text = stringResource(R.string.paywall_title),
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.paywall_lead),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(40.dp))

        if (isPro) {
            Text(
                text = stringResource(R.string.paywall_thanks_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.paywall_thanks_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(40.dp))
            Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.paywall_close))
            }
        } else {
            Benefit(stringResource(R.string.paywall_benefit_story))
            Benefit(stringResource(R.string.paywall_benefit_future))
            Benefit(stringResource(R.string.paywall_benefit_once))

            Spacer(Modifier.height(24.dp))

            // 「いま解除される機能は無い」ことを正直に書く
            Text(
                text = stringResource(R.string.paywall_honest_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(32.dp))

            when (val p = price) {
                is PriceState.Loading -> Text(
                    text = stringResource(R.string.paywall_price_loading),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                is PriceState.Unavailable -> Text(
                    text = stringResource(R.string.paywall_unavailable),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )

                is PriceState.Available -> {
                    // 価格と「買い切り(定期課金ではない)」を購入前に明示する
                    Text(
                        text = p.label,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.paywall_price_once),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                busy = true
                                message = null
                                val activity = context.findActivity()
                                if (activity == null) {
                                    message = context.getString(R.string.paywall_msg_error)
                                } else {
                                    when (val r = AppGraph.billing.launchPurchase(activity)) {
                                        is PurchaseResult.Success -> onClose()
                                        is PurchaseResult.Cancelled -> Unit  // 黙って戻る
                                        is PurchaseResult.Offline ->
                                            message = context.getString(R.string.paywall_msg_offline)
                                        is PurchaseResult.Pending ->
                                            message = context.getString(R.string.paywall_msg_pending)
                                        is PurchaseResult.NothingToRestore,
                                        is PurchaseResult.Error,
                                        -> message = context.getString(R.string.paywall_msg_error)
                                    }
                                }
                                busy = false
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.paywall_cta))
                    }
                }
            }

            TextButton(
                onClick = {
                    scope.launch {
                        busy = true
                        message = null
                        message = when (AppGraph.billing.restore()) {
                            is PurchaseResult.Success -> context.getString(R.string.paywall_msg_restored)
                            is PurchaseResult.NothingToRestore ->
                                context.getString(R.string.paywall_msg_nothing_to_restore)
                            is PurchaseResult.Offline -> context.getString(R.string.paywall_msg_offline)
                            else -> context.getString(R.string.paywall_msg_error)
                        }
                        busy = false
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.paywall_restore))
            }
            TextButton(onClick = onClose, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.paywall_close))
            }
        }

        message?.let {
            Spacer(Modifier.height(8.dp))
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Benefit(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.Check,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.size(12.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}
