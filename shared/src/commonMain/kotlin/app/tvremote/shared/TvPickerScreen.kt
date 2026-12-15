package app.tvremote.shared

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tvremote.atv.Tv
import app.tvremote.atv.parseIpv4

/** "Choose your TV": TVs found on the Wi-Fi, tips when yours is missing, and a typed address. */
@Composable
internal fun TvPickerScreen(
    discovery: Discovery,
    current: Tv?,
    isPaired: (String) -> Boolean,
    onPick: (Tv) -> Unit,
    onBack: (() -> Unit)?,
    openSettings: () -> Unit,
) {
    // Search only while this screen is showing.
    DisposableEffect(discovery) {
        discovery.start()
        onDispose { discovery.stop() }
    }
    val found by discovery.found.collectAsState()
    val denied by discovery.localNetworkDenied.collectAsState()
    val ipState = rememberTextFieldState(current?.host ?: "")
    val address = parseIpv4(ipState.text.toString())

    Column(Modifier.fillMaxSize().imePadding()) {
        if (onBack != null) {
            Box(Modifier.padding(start = 12.dp, top = 8.dp)) { HeaderButton(Icon.ChevronLeft, "Back", onBack) }
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = if (onBack != null) 4.dp else 28.dp),
        ) {
            item {
                Txt("Choose your TV", Type.Display)
                Spacer(Modifier.height(8.dp))
                Txt("Your phone and the Chromecast must be on the same Wi-Fi network.", Type.Body)
                Spacer(Modifier.height(28.dp))
                if (denied) {
                    LocalNetworkCard(openSettings)
                } else {
                    Searching(if (found.isEmpty()) "Looking for TVs…" else "Looking for TVs, ${found.size} found")
                }
            }
            items(found, key = { it.host }) { tv ->
                ListRow(
                    tv.name,
                    sub = if (tv.host == current?.host) "${tv.host}, current TV" else tv.host,
                    value = if (isPaired(tv.host)) "Paired" else "New",
                ) { onPick(tv) }
            }
            item {
                NotInList(
                    "TV not in the list?",
                    listOf(
                        "Wake the TV with its own remote. A sleeping Chromecast may not answer.",
                        "Check both are on the same Wi-Fi. Guest networks often hide devices from each other.",
                        "Still missing? Type its address below.",
                    ),
                )
            }
        }
        AddressEntry(
            label = "TV's IP address",
            hint = "On the TV: Settings › Network & Internet › your Wi-Fi",
            state = ipState,
            placeholder = "192.168.1.20",
            canConnect = address != null,
            onConnect = { address?.let { onPick(Tv(it, it)) } },
        )
    }
}
