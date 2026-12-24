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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.GoogleProfile
import com.example.data.local.GoogleSignInOutcome
import com.example.data.local.LicenseManager
import com.example.data.local.LocalAuthManager
import com.example.ui.theme.CharcoalCanvas
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedContainer
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import kotlinx.coroutines.launch

@Composable
fun SignInScreen(
    hasExistingAccount: Boolean,
    isBusy: Boolean,
    errorMessage: String?,
    onClearError: () -> Unit,
    onGoogleSuccess: (GoogleProfile) -> Unit,
    onSignUp: (name: String, email: String, password: String) -> Unit,
    onSignIn: (email: String, password: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val googleConfigured = remember(context) { LocalAuthManager.isGoogleSignInConfigured(context) }

    var isSignUpMode by rememberSaveable(hasExistingAccount) { mutableStateOf(!hasExistingAccount) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var googleLoading by remember { mutableStateOf(false) }
    var localNotice by rememberSaveable { mutableStateOf<String?>(null) }
    var showSupportDialog by rememberSaveable { mutableStateOf(false) }

    val activeError = errorMessage ?: localNotice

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
            // Hero Banner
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
                            text = "Tables • KOT Printing • GST Billing",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Sign in with Google, or create your Chopal account in seconds. Everything saves safely on this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSecondary,
                    textAlign = TextAlign.Center
                )

                // Google Sign-In option (real Credential Manager with graceful fallback notice)
                Surface(
                    color = CharcoalCard,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                onClearError()
                                localNotice = null
                                if (!googleConfigured) {
                                    localNotice = "Google Sign-In isn't set up in this APK build. Use the email form below to get straight in."
                                    return@Button
                                }
                                scope.launch {
                                    googleLoading = true
                                    val outcome = LocalAuthManager.requestGoogleSignIn(context)
                                    googleLoading = false
                                    when (outcome) {
                                        is GoogleSignInOutcome.Success -> onGoogleSuccess(outcome.profile)
                                        is GoogleSignInOutcome.Cancelled -> Unit
                                        is GoogleSignInOutcome.Unavailable -> {
                                            localNotice = outcome.message
                                        }
                                    }
                                }
                            },
                            enabled = !isBusy && !googleLoading,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color(0xFF1F2430)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("google_sign_in_button")
                        ) {
                            if (googleLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = Color(0xFF1F2430)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("Connecting to Google...", fontWeight = FontWeight.SemiBold)
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.AccountCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Continue with Google", fontWeight = FontWeight.Bold)
                            }
                        }

                        if (!googleConfigured) {
                            Text(
                                text = "Google Sign-In unavailable in this APK — use Sign Up / Sign In below.",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // Divider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = "OR USE EMAIL",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkSecondary,
                        fontWeight = FontWeight.SemiBold
                    )
                    HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
                }

                // Local Sign Up / Sign In Card
                Surface(
                    color = CharcoalCard,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = isSignUpMode,
                                onClick = {
                                    isSignUpMode = true
                                    localNotice = null
                                    onClearError()
                                },
                                label = {
                                    Text(
                                        "Sign Up",
                                        fontWeight = if (isSignUpMode) FontWeight.Bold else FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("auth_tab_signup")
                            )
                            FilterChip(
                                selected = !isSignUpMode,
                                onClick = {
                                    isSignUpMode = false
                                    localNotice = null
                                    onClearError()
                                },
                                label = {
                                    Text(
                                        "Sign In",
                                        fontWeight = if (!isSignUpMode) FontWeight.Bold else FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("auth_tab_signin")
                            )
                        }

                        if (isSignUpMode) {
                            OutlinedTextField(
                                value = name,
                                onValueChange = {
                                    name = it.take(60)
                                    localNotice = null
                                    onClearError()
                                },
                                label = { Text("Your Name (optional)") },
                                placeholder = { Text("e.g. Koushal") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Person, contentDescription = null, tint = InkSecondary)
                                },
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_name_input")
                            )
                        }

                        OutlinedTextField(
                            value = email,
                            onValueChange = {
                                email = it.take(120)
                                localNotice = null
                                onClearError()
                            },
                            label = { Text("Email Address") },
                            placeholder = { Text("you@example.com") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Email, contentDescription = null, tint = InkSecondary)
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_email_input")
                        )

                        OutlinedTextField(
                            value = password,
                            onValueChange = {
                                password = it.take(64)
                                localNotice = null
                                onClearError()
                            },
                            label = { Text(if (isSignUpMode) "Create Password (min 4 chars)" else "Password") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Lock, contentDescription = null, tint = InkSecondary)
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = { passwordVisible = !passwordVisible },
                                    modifier = Modifier.testTag("auth_toggle_password")
                                ) {
                                    Icon(
                                        imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                        tint = InkSecondary
                                    )
                                }
                            },
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_password_input")
                        )

                        if (!activeError.isNullOrBlank()) {
                            Surface(
                                color = DangerRedContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = activeError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DangerRed,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }

                        Button(
                            onClick = {
                                localNotice = null
                                onClearError()
                                if (isSignUpMode) {
                                    onSignUp(name.trim(), email.trim(), password)
                                } else {
                                    onSignIn(email.trim(), password)
                                }
                            },
                            enabled = !isBusy && !googleLoading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("auth_submit_button")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(if (isSignUpMode) "Creating Account..." else "Signing In...")
                            } else {
                                Text(
                                    text = if (isSignUpMode) "Create Account & Open POS" else "Sign In",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Non-blocking UPI payment & owner support button
                TextButton(
                    onClick = { showSupportDialog = true },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("open_upi_support_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountBalanceWallet,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("UPI Payment & Support")
                }

                Spacer(Modifier.height(6.dp))
            }
        }
    }

    if (showSupportDialog) {
        UpiSupportDialog(onDismiss = { showSupportDialog = false })
    }
}

@Composable
private fun UpiSupportDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CharcoalCard,
        title = { Text("UPI Payment & Support", color = InkPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Need help or paying for Chopal POS? Use the UPI ID or support email below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
                Surface(
                    color = CharcoalElevated,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("UPI ID", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                            Text(
                                LicenseManager.OWNER_UPI_ID,
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = FontFamily.Monospace,
                                color = InkPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        IconButton(onClick = {
                            clipboard.setText(AnnotatedString(LicenseManager.OWNER_UPI_ID))
                            Toast.makeText(context, "UPI ID copied", Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy UPI ID", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                Surface(
                    color = CharcoalElevated,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Support Email", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                            Text(
                                LicenseManager.OWNER_EMAIL,
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        IconButton(onClick = {
                            clipboard.setText(AnnotatedString(LicenseManager.OWNER_EMAIL))
                            Toast.makeText(context, "Support email copied", Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy email", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                Button(
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, LicenseManager.buildUpiPaymentUri("Chopal"))
                        runCatching {
                            context.startActivity(Intent.createChooser(intent, "Pay with UPI"))
                        }.onFailure {
                            Toast.makeText(context, "No UPI app found. Pay to ${LicenseManager.OWNER_UPI_ID}", Toast.LENGTH_LONG).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Pay with UPI App")
                }
                OutlinedButton(
                    onClick = {
                        val emailIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${LicenseManager.OWNER_EMAIL}")).apply {
                            putExtra(Intent.EXTRA_SUBJECT, "Chopal POS Support")
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(emailIntent, "Email Support"))
                        }.onFailure {
                            Toast.makeText(context, "No email app found", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Email Support")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
