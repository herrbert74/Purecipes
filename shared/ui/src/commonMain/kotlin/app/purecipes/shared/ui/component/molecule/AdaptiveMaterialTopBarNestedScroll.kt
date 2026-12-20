package app.purecipes.shared.ui.component.molecule

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import app.purecipes.shared.ui.component.usesNativeIosBars

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Modifier.adaptiveMaterialTopBarNestedScroll(
	scrollBehavior: TopAppBarScrollBehavior,
): Modifier {
	return if (usesNativeIosBars()) {
		this
	} else {
		nestedScroll(scrollBehavior.nestedScrollConnection)
	}
}
