package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.LicenseManager
import com.example.data.model.sanitizeDecimalInput
import com.example.ui.theme.CharcoalCanvas
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedContainer
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.OnlineGreen

@Composable
fun LicenseGateScreen(
    deviceCode: String,
    isBusy: Boolean,
    onActivate: (utrReference: String, activationCode: String) -> Boolean
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var amountInr by rememberSaveable { mutableStateOf("") }
    var utrReference by rememberSaveable { mutableStateOf("") }
    var activationCode by rememberSaveable { mutableStateOf("") }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }

    val bannerPreview = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_chopal_banner_1798095895038)
    } else null
    val logoPreview = if (LocalInspectionMode.current) {
        painterResource(R.drawable.ic_chopal_logo_1798095895279)
    } else null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CharcoalCanvas)
            .safeDrawingPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Hero Banner matching Chopal dark aesthetic
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .aspectRatio(16f / 9f)
            ) {
                AsyncImage(
                    model = R.drawable.img_chopal_banner_1798095895038,
                    contentDescription = "Chopal restaurant dining banner",
                    placeholder = bannerPreview,
                    error = bannerPreview,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    CharcoalCanvas.copy(alpha = 0.5f),
                                    CharcoalCanvas
                                )
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = R.drawable.ic_chopal_logo_1798095895279,
                        contentDescription = "Chopal emblem",
                        placeholder = logoPreview,
                        error = logoPreview,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                RoundedCornerShape(15.dp)
                            )
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "CHOPAL POS",
                            style = MaterialTheme.typography.headlineMedium,
                            color = InkPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Offline Restaurant Suite • No Sign-In Needed",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 540.dp)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Pay once via UPI to unlock full on-device access — tables, KOT printing, GST billing, and sales reports work offline with zero login.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSecondary
                )

                // Step 1: Pay via UPI
                GateStepCard(
                    stepLabel = "STEP 1",
                    title = "Pay via UPI",
                    icon = Icons.Rounded.AccountBalanceWallet
                ) {
                    CopyableValueRow(
                        label = "UPI ID",
                        value = LicenseManager.OWNER_UPI_ID,
                        isMonospace = true,
                        copyTestTag = "copy_upi_button",
                        onCopy = {
                            clipboard.setText(AnnotatedString(LicenseManager.OWNER_UPI_ID))
                            Toast.makeText(context, "UPI ID copied", Toast.LENGTH_SHORT).show()
                        }
                    )

                    Spacer(Modifier.height(8.dp))

                    OutlinedTextField(
                        value = amountInr,
                        onValueChange = { amountInr = sanitizeDecimalInput(it, maxDecimals = 2) },
                        label = { Text("Amount in ₹ (optional)") },
                        placeholder = { Text("Enter agreed plan amount") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("upi_amount_input")
                    )

                    Spacer(Modifier.height(10.dp))

                    Button(
                        onClick = {
                            val upiUri = LicenseManager.buildUpiPaymentUri(deviceCode, amountInr)
                            val intent = Intent(Intent.ACTION_VIEW, upiUri)
                            runCatching {
                                context.startActivity(Intent.createChooser(intent, "Pay with UPI"))
                            }.onFailure {
                                Toast.makeText(
                                    context,
                                    "No UPI app found. Pay manually to ${LicenseManager.OWNER_UPI_ID}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pay_upi_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Pay with UPI App", fontWeight = FontWeight.Bold)
                    }
                }

                // Step 2: Send Payment Proof
                GateStepCard(
                    stepLabel = "STEP 2",
                    title = "Send Payment Proof",
                    icon = Icons.Rounded.Email
                ) {
                    CopyableValueRow(
                        label = "Your Device Code",
                        value = deviceCode,
                        isMonospace = true,
                        copyTestTag = "copy_device_code_button",
                        onCopy = {
                            clipboard.setText(AnnotatedString(deviceCode))
                            Toast.makeText(context, "Device Code copied", Toast.LENGTH_SHORT).show()
                        }
                    )

                    Spacer(Modifier.height(8.dp))

                    CopyableValueRow(
                        label = "Support Email",
                        value = LicenseManager.OWNER_EMAIL,
                        isMonospace = false,
                        copyTestTag = "copy_owner_email_button",
                        onCopy = {
                            clipboard.setText(AnnotatedString(LicenseManager.OWNER_EMAIL))
                            Toast.makeText(context, "Support email copied", Toast.LENGTH_SHORT).show()
                        }
                    )

                    Spacer(Modifier.height(8.dp))

                    OutlinedTextField(
                        value = utrReference,
                        onValueChange = { utrReference = it.take(60) },
                        label = { Text("UPI UTR / Reference ID") },
                        placeholder = { Text("e.g. 435912345678") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("utr_reference_input")
                    )

                    Spacer(Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = {
                            val emailIntent = LicenseManager.buildProofEmailIntent(
                                deviceCode = deviceCode,
                                utrReference = utrReference,
                                amountInr = amountInr
                            )
                            runCatching {
                                context.startActivity(Intent.createChooser(emailIntent, "Email Payment Proof"))
                            }.onFailure {
                                clipboard.setText(AnnotatedString(LicenseManager.OWNER_EMAIL))
                                Toast.makeText(
                                    context,
                                    "No email app found. Email copied: ${LicenseManager.OWNER_EMAIL}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("email_proof_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Email,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Email Payment Proof", fontWeight = FontWeight.SemiBold)
                    }
                }

                // Step 3: Enter Activation Code
                GateStepCard(
                    stepLabel = "STEP 3",
                    title = "Enter Activation Code",
                    icon = Icons.Rounded.Key
                ) {
                    Text(
                        text = "After verifying your UPI payment, we reply to your email with your 8-character Activation Code tied to this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )

                    Spacer(Modifier.height(10.dp))

                    OutlinedTextField(
                        value = activationCode,
                        onValueChange = {
                            activationCode = it.take(12)
                            if (errorMessage != null) errorMessage = null
                        },
                        label = { Text("Activation Code (XXXX-XXXX)") },
                        placeholder = { Text("ABCD-1234") },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters
                        ),
                        singleLine = true,
                        isError = errorMessage != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("activation_code_input")
                    )

                    if (errorMessage != null) {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            color = DangerRedContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = DangerRed,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Button(
                        onClick = {
                            val trimmedCode = activationCode.trim()
                            if (trimmedCode.isEmpty()) {
                                errorMessage = "Enter the 8-character Activation Code sent after payment."
                                return@Button
                            }
                            val unlocked = onActivate(utrReference.trim(), trimmedCode)
                            if (!unlocked) {
                                errorMessage = "Invalid Activation Code for device $deviceCode. Double-check the code or email ${LicenseManager.OWNER_EMAIL}."
                            }
                        },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = OnlineGreen,
                            contentColor = CharcoalCanvas
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("activate_app_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LockOpen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isBusy) "Activating..." else "Activate & Open POS",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Contact footer
                Surface(
                    color = CharcoalCard,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = "Manual UPI activation keeps the app 100% offline with no login issues. Need help? Contact ${LicenseManager.OWNER_EMAIL}",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                Text(
                    text = "Data stays stored securely on this device.",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 18.dp)
                )
            }
        }
    }
}

@Composable
private fun GateStepCard(
    stepLabel: String,
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        color = CharcoalCard,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column {
                    Text(
                        text = stepLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = InkPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun CopyableValueRow(
    label: String,
    value: String,
    isMonospace: Boolean,
    copyTestTag: String,
    onCopy: () -> Unit
) {
    Surface(
        color = CharcoalElevated,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = if (isMonospace) FontFamily.Monospace else FontFamily.Default,
                    fontWeight = FontWeight.SemiBold,
                    color = InkPrimary
                )
            }
            IconButton(
                onClick = onCopy,
                modifier = Modifier.testTag(copyTestTag)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = "Copy $label",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
