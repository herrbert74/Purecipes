package app.purecipes.feature.auth.ui.registration

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import app.purecipes.shared.domain.model.PASSWORD_POLICY_SUPPORTING_TEXT
import app.purecipes.shared.ui.icon.AppIcons
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.button.AdaptiveButton
import com.mohamedrejeb.calf.ui.button.AdaptiveIconButton
import com.mohamedrejeb.calf.ui.progress.AdaptiveCircularProgressIndicator
import org.jetbrains.compose.resources.stringResource
import purecipes.shared.ui.generated.resources.Res
import purecipes.shared.ui.generated.resources.hide_confirm_password
import purecipes.shared.ui.generated.resources.hide_password
import purecipes.shared.ui.generated.resources.show_confirm_password
import purecipes.shared.ui.generated.resources.show_password

@Composable
internal fun RegistrationForm(
	displayName: String,
	email: String,
	emailError: String?,
	password: String,
	passwordError: String?,
	confirmPassword: String,
	confirmPasswordError: String?,
	isBusy: Boolean,
	onDisplayNameChange: (String) -> Unit,
	onEmailChange: (String) -> Unit,
	onPasswordChange: (String) -> Unit,
	onConfirmPasswordChange: (String) -> Unit,
	onSubmit: () -> Unit,
) {
	var isPasswordVisible by remember { mutableStateOf(false) }
	var isConfirmPasswordVisible by remember { mutableStateOf(false) }
	val emailFocusRequester = remember { FocusRequester() }
	val passwordFocusRequester = remember { FocusRequester() }
	val confirmPasswordFocusRequester = remember { FocusRequester() }
	val focusManager = LocalFocusManager.current
	Surface(
		modifier = Modifier.fillMaxWidth(),
		shape = PurecipesTheme.shapes.large,
		tonalElevation = PurecipesTheme.space.quark,
	) {
		Column(
			modifier = Modifier.padding(PurecipesTheme.space.m),
			verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.m),
		) {
			OutlinedTextField(
				value = displayName,
				onValueChange = onDisplayNameChange,
				modifier = Modifier.fillMaxWidth(),
				label = { Text("Display name") },
				singleLine = true,
				keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
				keyboardActions = KeyboardActions(
					onNext = { emailFocusRequester.requestFocus() },
				),
			)
			OutlinedTextField(
				value = email,
				onValueChange = onEmailChange,
				modifier = Modifier
					.fillMaxWidth()
					.focusRequester(emailFocusRequester)
					.fieldErrorSemantics(emailError)
					.testTag(REGISTRATION_EMAIL_FIELD_TAG),
				label = { Text("Email") },
				singleLine = true,
				keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
				keyboardActions = KeyboardActions(
					onNext = { passwordFocusRequester.requestFocus() },
				),
				isError = emailError != null,
				supportingText = emailError?.let { error ->
					{
						Text(
							text = error,
							modifier = Modifier.testTag(REGISTRATION_EMAIL_ERROR_TAG),
						)
					}
				},
			)
			OutlinedTextField(
				value = password,
				onValueChange = onPasswordChange,
				modifier = Modifier
					.fillMaxWidth()
					.focusRequester(passwordFocusRequester)
					.fieldErrorSemantics(passwordError)
					.testTag(REGISTRATION_PASSWORD_FIELD_TAG),
				label = { Text("Password") },
				singleLine = true,
				keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
				keyboardActions = KeyboardActions(
					onNext = { confirmPasswordFocusRequester.requestFocus() },
				),
				isError = passwordError != null,
				supportingText = when {
					passwordError != null -> {
						{
							Text(
								text = passwordError,
								modifier = Modifier.testTag(REGISTRATION_PASSWORD_ERROR_TAG),
							)
						}
					}

					else -> {
						{
							Text(
								text = PASSWORD_POLICY_SUPPORTING_TEXT,
								modifier = Modifier.testTag(REGISTRATION_PASSWORD_POLICY_SUPPORTING_TEXT_TAG),
							)
						}
					}
				},
				visualTransformation = if (isPasswordVisible) {
					VisualTransformation.None
				} else {
					PasswordVisualTransformation()
				},
				trailingIcon = {
					AdaptiveIconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
						Icon(
							imageVector = if (isPasswordVisible) {
								AppIcons.VisibilityOff
							} else {
								AppIcons.Visibility
							},
							contentDescription = stringResource(
								if (isPasswordVisible) {
									Res.string.hide_password
								} else {
									Res.string.show_password
								},
							),
						)
					}
				},
			)
			OutlinedTextField(
				value = confirmPassword,
				onValueChange = onConfirmPasswordChange,
				modifier = Modifier
					.fillMaxWidth()
					.focusRequester(confirmPasswordFocusRequester)
					.fieldErrorSemantics(confirmPasswordError)
					.testTag(REGISTRATION_CONFIRM_PASSWORD_FIELD_TAG),
				label = { Text("Confirm password") },
				singleLine = true,
				keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
				keyboardActions = KeyboardActions(
					onDone = { focusManager.clearFocus() },
				),
				isError = confirmPasswordError != null,
				supportingText = confirmPasswordError?.let { error ->
					{
						Text(
							text = error,
							modifier = Modifier.testTag(REGISTRATION_CONFIRM_PASSWORD_ERROR_TAG),
						)
					}
				},
				visualTransformation = if (isConfirmPasswordVisible) {
					VisualTransformation.None
				} else {
					PasswordVisualTransformation()
				},
				trailingIcon = {
					AdaptiveIconButton(onClick = { isConfirmPasswordVisible = !isConfirmPasswordVisible }) {
						Icon(
							imageVector = if (isConfirmPasswordVisible) {
								AppIcons.VisibilityOff
							} else {
								AppIcons.Visibility
							},
							contentDescription = stringResource(
								if (isConfirmPasswordVisible) {
									Res.string.hide_confirm_password
								} else {
									Res.string.show_confirm_password
								},
							),
						)
					}
				},
			)
			AdaptiveButton(
				modifier = Modifier
					.fillMaxWidth()
					.defaultMinSize(minHeight = PurecipesTheme.space.xxl)
					.testTag(REGISTRATION_SUBMIT_TAG),
				onClick = onSubmit,
				enabled = !isBusy,
			) {
				if (isBusy) {
					AdaptiveCircularProgressIndicator(
						modifier = Modifier.size(PurecipesTheme.space.m),
						strokeWidth = PurecipesTheme.space.quark,
					)
				} else {
					Text(text = "Create account")
				}
			}
		}
	}
}

private fun Modifier.fieldErrorSemantics(errorMessage: String?): Modifier =
	if (errorMessage != null) {
		semantics { error(errorMessage) }
	} else {
		this
	}
