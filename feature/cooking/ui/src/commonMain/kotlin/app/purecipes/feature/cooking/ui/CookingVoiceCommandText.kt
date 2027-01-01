package app.purecipes.feature.cooking.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

private val QUOTED_VOICE_COMMAND = Regex("""“[^”]+”|"[^"]+"""")

internal fun annotatedCookingVoiceCommandText(text: String): AnnotatedString =
	buildAnnotatedString {
		var cursor = 0
		QUOTED_VOICE_COMMAND.findAll(text).forEach { match ->
			if (match.range.first > cursor) {
				append(text.substring(cursor, match.range.first))
			}
			withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
				append(match.value)
			}
			cursor = match.range.last + 1
		}
		if (cursor < text.length) {
			append(text.substring(cursor))
		}
	}
