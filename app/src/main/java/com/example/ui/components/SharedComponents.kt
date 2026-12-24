package com.example.ui.components

import android.content.Intent
import android.widget.Toast
import java.util.Locale
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TableRestaurant
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TableRestaurant
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.SyncStatus
import com.example.ui.theme.CharcoalCanvas
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.MonoReceiptStyle
import com.example.ui.theme.NonVegRed
import com.example.ui.theme.OfflineAmber
import com.example.ui.theme.OnlineGreen
import com.example.ui.theme.VegGreen
import com.example.viewmodel.AppDestination
import com.example.viewmodel.TicketPreviewData

@Composable
fun ChopalTopBar(
    restaurantName: String,
    screenTitle: String,
    syncStatus: SyncStatus,
    onSettingsClick: () -> Unit,
    showQuickSettings: Boolean = false
) {
    Surface(
        color = CharcoalSurface,
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = restaurantName.uppercase(Locale.getDefault()),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = screenTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                SyncStatusPill(syncStatus = syncStatus)
                if (showQuickSettings) {
                    IconButton(onClick = onSettingsClick) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Open Settings",
                            tint = InkPrimary
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
fun SyncStatusPill(syncStatus: SyncStatus) {
    val (color, icon) = when {
        syncStatus.isLocalOnly -> OnlineGreen to Icons.Rounded.PhoneAndroid
        !syncStatus.isOnline -> OfflineAmber to Icons.Rounded.CloudOff
        syncStatus.hasPendingWrites -> MaterialTheme.colorScheme.primary to Icons.Rounded.Sync
        else -> OnlineGreen to Icons.Rounded.CloudDone
    }
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier.border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = syncStatus.label,
                tint = color,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = syncStatus.label,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

/**
 * Custom persistent bottom bar with primary tabs and the Settings gear icon
 * explicitly anchored at the very bottom right with 48dp+ touch targets and
 * navigation bar safe insets.
 */
@Composable
fun ChopalBottomBar(
    current: AppDestination,
    activeOrderCount: Int,
    cartItemCount: Int,
    onSelect: (AppDestination) -> Unit
) {
    Surface(
        color = CharcoalSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomTabItem(
                    label = "Tables",
                    selected = current == AppDestination.TABLES,
                    icon = if (current == AppDestination.TABLES) Icons.Rounded.TableRestaurant else Icons.Outlined.TableRestaurant,
                    badgeCount = 0,
                    testTag = "nav_tables",
                    modifier = Modifier.weight(1f),
                    onClick = { onSelect(AppDestination.TABLES) }
                )
                BottomTabItem(
                    label = "POS",
                    selected = current == AppDestination.POS,
                    icon = if (current == AppDestination.POS) Icons.Rounded.PointOfSale else Icons.Outlined.PointOfSale,
                    badgeCount = cartItemCount,
                    testTag = "nav_pos",
                    modifier = Modifier.weight(1f),
                    onClick = { onSelect(AppDestination.POS) }
                )
                BottomTabItem(
                    label = "Orders",
                    selected = current == AppDestination.ORDERS,
                    icon = if (current == AppDestination.ORDERS) Icons.Rounded.ReceiptLong else Icons.Outlined.ReceiptLong,
                    badgeCount = activeOrderCount,
                    testTag = "nav_orders",
                    modifier = Modifier.weight(1f),
                    onClick = { onSelect(AppDestination.ORDERS) }
                )
                BottomTabItem(
                    label = "Sales",
                    selected = current == AppDestination.SALES,
                    icon = if (current == AppDestination.SALES) Icons.Rounded.BarChart else Icons.Outlined.BarChart,
                    badgeCount = 0,
                    testTag = "nav_sales",
                    modifier = Modifier.weight(1f),
                    onClick = { onSelect(AppDestination.SALES) }
                )

                // Vertical subtle divider isolating the bottom-right Settings gear button
                Box(
                    modifier = Modifier
                        .height(32.dp)
                        .width(1.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
                Spacer(Modifier.width(4.dp))

                // Settings gear icon strictly at the very bottom right
                val settingsSelected = current == AppDestination.SETTINGS
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (settingsSelected) MaterialTheme.colorScheme.primaryContainer
                            else Color.Transparent
                        )
                        .clickable { onSelect(AppDestination.SETTINGS) }
                        .testTag("settings_gear_bottom_right"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (settingsSelected) Icons.Rounded.Settings else Icons.Outlined.Settings,
                        contentDescription = "Settings & Customization",
                        tint = if (settingsSelected) MaterialTheme.colorScheme.primary else InkSecondary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomTabItem(
    label: String,
    selected: Boolean,
    icon: ImageVector,
    badgeCount: Int,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val contentColor = if (selected) activeColor else InkSecondary
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(58.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (selected) activeColor.copy(alpha = 0.16f) else Color.Transparent)
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
fun VegNonVegDot(veg: Boolean, modifier: Modifier = Modifier) {
    val color = if (veg) VegGreen else NonVegRed
    Box(
        modifier = modifier
            .size(14.dp)
            .border(1.5.dp, color, RoundedCornerShape(3.dp)),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
    }
}

@Composable
fun StatusBadge(
    label: String,
    textColor: Color,
    backgroundColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(backgroundColor)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun TicketPreviewDialog(
    data: TicketPreviewData,
    isBusy: Boolean,
    onPrint: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = CharcoalCard,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(data.title, style = MaterialTheme.typography.titleLarge, color = InkPrimary)
                        Text(data.subtitle, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_ticket_preview")) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close preview", tint = InkSecondary)
                    }
                }

                if (data.statusNote.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = data.statusNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Authentic thermal paper preview card
                Surface(
                    color = Color(0xFFF6F4EE),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp)
                    ) {
                        Text(
                            text = data.formatted.previewText,
                            style = MonoReceiptStyle,
                            color = Color(0xFF1A1A1A)
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, data.title)
                                putExtra(Intent.EXTRA_TEXT, data.formatted.previewText)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(shareIntent, "Share ${data.title}"))
                            }.onFailure {
                                Toast.makeText(context, "No app available to share ticket", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("share_ticket_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share ticket", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
                    }

                    Button(
                        onClick = onPrint,
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1.4f)
                            .height(48.dp)
                            .testTag("print_ticket_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Print, contentDescription = "Print via Bluetooth", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isBusy) "Printing..." else "Print Bluetooth")
                    }
                }

                if (data.printerAddress.isBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "No printer paired yet — open bottom-right Settings → Printer to select your 58mm/80mm Bluetooth thermal printer.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                }
            }
        }
    }
}
