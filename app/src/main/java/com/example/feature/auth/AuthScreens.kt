package com.example.feature.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.designsystem.DevSphereCard
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.PrimaryActionButton
import com.example.ui.theme.DevSphereTheme

@Composable
fun AuthScreen(
  viewModel: AuthViewModel,
  onAuthenticated: (onboardingRequired: Boolean) -> Unit,
  onExploreGuest: () -> Unit,
  onOpenLegal: () -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val colors = DevSphereTheme.colors
  var showPassword by remember { mutableStateOf(false) }

  val fieldColors = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = colors.colorAccent,
    unfocusedBorderColor = colors.colorDivider,
    focusedTextColor = colors.colorTextPrimary,
    unfocusedTextColor = colors.colorTextPrimary,
    focusedLabelColor = colors.colorAccent,
    unfocusedLabelColor = colors.colorTextSecondary,
    cursorColor = colors.colorAccent,
  )

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground)
      .statusBarsPadding()
      .navigationBarsPadding()
      .imePadding(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier
        .widthIn(max = 520.dp)
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 20.dp),
      horizontalAlignment = Alignment.Start,
    ) {
      if (state.mode != AuthMode.LOGIN) {
        IconButton(
          onClick = { viewModel.switchMode(AuthMode.LOGIN) },
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("auth_back_button"),
        ) {
          Icon(
            imageVector = LucideIcons.ArrowLeft,
            contentDescription = "Back to sign in",
            tint = colors.colorTextPrimary,
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
      } else {
        Spacer(modifier = Modifier.height(16.dp))
      }

      Row(verticalAlignment = Alignment.CenterVertically) {
        Image(
          painter = painterResource(id = R.drawable.ic_devsphere_foreground_1796345110772),
          contentDescription = "DevSphere mark",
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.colorSurfaceElevated),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column {
          Text(
            text = "DevSphere",
            style = MaterialTheme.typography.headlineMedium,
            color = colors.colorTextPrimary,
          )
          Text(
            text = "Build, share, and collaborate.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.colorTextSecondary,
          )
        }
      }

      Spacer(modifier = Modifier.height(24.dp))

      Text(
        text = when (state.mode) {
          AuthMode.LOGIN -> "Welcome back"
          AuthMode.REGISTER -> "Create your developer account"
          AuthMode.FORGOT_PASSWORD -> "Recover your password"
          AuthMode.VERIFY_EMAIL -> "Verify your email"
        },
        style = MaterialTheme.typography.headlineLarge,
        color = colors.colorTextPrimary,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = when (state.mode) {
          AuthMode.LOGIN -> "Sign in with your DevSphere email and password."
          AuthMode.REGISTER -> "Join developers building projects, sharing insights, and learning together."
          AuthMode.FORGOT_PASSWORD -> "Enter your email address to receive a Firebase password reset link."
          AuthMode.VERIFY_EMAIL -> "Open the verification link sent to your email address to unlock all DevSphere features."
        },
        style = MaterialTheme.typography.bodyMedium,
        color = colors.colorTextSecondary,
      )

      Spacer(modifier = Modifier.height(20.dp))

      if (!state.infoMessage.isNullOrBlank()) {
        Surface(
          color = colors.colorAccentContainer,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = state.infoMessage!!,
            style = MaterialTheme.typography.bodySmall,
            color = colors.colorAccentContainerOn,
            modifier = Modifier.padding(14.dp),
          )
        }
        Spacer(modifier = Modifier.height(14.dp))
      }

      if (!state.errorMessage.isNullOrBlank()) {
        Surface(
          color = colors.colorError.copy(alpha = 0.12f),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = state.errorMessage!!,
            style = MaterialTheme.typography.bodySmall,
            color = colors.colorError,
            modifier = Modifier.padding(14.dp),
          )
        }
        Spacer(modifier = Modifier.height(14.dp))
      }

      DevSphereCard {
        Column(modifier = Modifier.padding(18.dp)) {
          when (state.mode) {
            AuthMode.LOGIN -> {
              OutlinedTextField(
                value = state.email,
                onValueChange = viewModel::updateEmail,
                label = { Text("Email") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("login_email_input"),
              )
              Spacer(modifier = Modifier.height(12.dp))
              OutlinedTextField(
                value = state.password,
                onValueChange = viewModel::updatePassword,
                label = { Text("Password") },
                singleLine = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                trailingIcon = {
                  IconButton(
                    onClick = { showPassword = !showPassword },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                  ) {
                    Icon(
                      imageVector = if (showPassword) LucideIcons.EyeOff else LucideIcons.Eye,
                      contentDescription = if (showPassword) "Hide password" else "Show password",
                    )
                  }
                },
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("login_password_input"),
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
              ) {
                TextButton(
                  onClick = { viewModel.switchMode(AuthMode.FORGOT_PASSWORD) },
                  modifier = Modifier.testTag("forgot_password_button"),
                ) {
                  Text("Forgot password?", color = colors.colorAccent)
                }
              }
              Spacer(modifier = Modifier.height(6.dp))
              PrimaryActionButton(
                text = "Sign In",
                loading = state.loading,
                onClick = { viewModel.submitLogin(onAuthenticated) },
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("login_submit_button"),
              )
            }

            AuthMode.REGISTER -> {
              OutlinedTextField(
                value = state.displayName,
                onValueChange = viewModel::updateDisplayName,
                label = { Text("Display name") },
                singleLine = true,
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("register_name_input"),
              )
              Spacer(modifier = Modifier.height(12.dp))
              OutlinedTextField(
                value = state.username,
                onValueChange = viewModel::updateUsername,
                label = { Text("Username") },
                prefix = { Text("@") },
                singleLine = true,
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("register_username_input"),
              )
              Spacer(modifier = Modifier.height(12.dp))
              OutlinedTextField(
                value = state.email,
                onValueChange = viewModel::updateEmail,
                label = { Text("Email") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("register_email_input"),
              )
              Spacer(modifier = Modifier.height(12.dp))
              OutlinedTextField(
                value = state.password,
                onValueChange = viewModel::updatePassword,
                label = { Text("Password (10+ characters)") },
                singleLine = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                  IconButton(onClick = { showPassword = !showPassword }) {
                    Icon(
                      imageVector = if (showPassword) LucideIcons.EyeOff else LucideIcons.Eye,
                      contentDescription = if (showPassword) "Hide password" else "Show password",
                    )
                  }
                },
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("register_password_input"),
              )
              Spacer(modifier = Modifier.height(12.dp))
              OutlinedTextField(
                value = state.confirmPassword,
                onValueChange = viewModel::updateConfirmPassword,
                label = { Text("Confirm password") },
                singleLine = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("register_confirm_password_input"),
              )
              Spacer(modifier = Modifier.height(10.dp))
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Checkbox(
                  checked = state.acceptedTerms,
                  onCheckedChange = viewModel::toggleTerms,
                  colors = CheckboxDefaults.colors(checkedColor = colors.colorAccent),
                  modifier = Modifier.testTag("register_terms_checkbox"),
                )
                Text(
                  text = "I accept the DevSphere Terms & Privacy Policy",
                  style = MaterialTheme.typography.bodySmall,
                  color = colors.colorTextSecondary,
                  modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onOpenLegal) {
                  Text("Read", color = colors.colorAccent)
                }
              }
              Spacer(modifier = Modifier.height(12.dp))
              PrimaryActionButton(
                text = "Create Account",
                loading = state.loading,
                onClick = { viewModel.submitRegister(onAuthenticated) },
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("register_submit_button"),
              )
            }

            AuthMode.FORGOT_PASSWORD -> {
              OutlinedTextField(
                value = state.email,
                onValueChange = viewModel::updateEmail,
                label = { Text("Account email") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("forgot_email_input"),
              )
              Spacer(modifier = Modifier.height(16.dp))
              PrimaryActionButton(
                text = "Send Reset Link",
                loading = state.loading,
                onClick = viewModel::submitForgotPassword,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("forgot_submit_button"),
              )
            }

            AuthMode.VERIFY_EMAIL -> {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = LucideIcons.MailCheck,
                  contentDescription = null,
                  tint = colors.colorAccent,
                  modifier = Modifier.size(28.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                  text = "Verification pending for ${state.email.ifBlank { "your account" }}",
                  style = MaterialTheme.typography.titleSmall,
                  color = colors.colorTextPrimary,
                )
              }
              Spacer(modifier = Modifier.height(12.dp))
              Text(
                text = "Tap the confirmation link in your email inbox, then press I've Verified to continue.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.colorTextSecondary,
              )
              Spacer(modifier = Modifier.height(16.dp))
              PrimaryActionButton(
                text = "I've Verified — Continue",
                loading = state.loading,
                onClick = { viewModel.refreshVerificationStatus(onAuthenticated) },
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("verify_confirm_button"),
              )
              Spacer(modifier = Modifier.height(8.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                TextButton(
                  onClick = viewModel::resendVerification,
                  enabled = state.resendCooldownSeconds == 0 && !state.loading,
                  modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("verify_resend_button"),
                ) {
                  val label = if (state.resendCooldownSeconds > 0) {
                    "Resend in ${state.resendCooldownSeconds}s"
                  } else {
                    "Resend email"
                  }
                  Text(label, color = colors.colorAccent)
                }
                TextButton(
                  onClick = { viewModel.switchMode(AuthMode.LOGIN) },
                  enabled = !state.loading,
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                  Text("Use another email", color = colors.colorTextSecondary)
                }
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(18.dp))

      if (state.mode == AuthMode.LOGIN) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "New to DevSphere?",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.colorTextSecondary,
          )
          TextButton(
            onClick = { viewModel.switchMode(AuthMode.REGISTER) },
            modifier = Modifier.testTag("switch_to_register_button"),
          ) {
            Text("Create account", color = colors.colorAccent)
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
          onClick = {
            viewModel.exploreAsGuest()
            onExploreGuest()
          },
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("explore_guest_button"),
        ) {
          Text("Explore public developer feed", color = colors.colorTextPrimary)
        }
      }
    }
  }
}
