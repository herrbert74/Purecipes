package app.purecipes.feature.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

fun navigationSerializersModule(): SerializersModule = SerializersModule {
	polymorphic(baseClass = NavKey::class) {
		subclass(AboutDestination.serializer())
		subclass(AccountDestination.serializer())
		subclass(AccountSettingsDestination.serializer())
		subclass(CookbookDetailDestination.serializer())
		subclass(CreateDestination.serializer())
		subclass(CreateEditorDestination.serializer())
		subclass(EmailRegistrationDestination.serializer())
		subclass(EmailSignInDestination.serializer())
		subclass(FeatureRequestDetailDestination.serializer())
		subclass(FeatureRequestsDestination.serializer())
		subclass(HomeDestination.serializer())
		subclass(HomeShelfDestination.serializer())
		subclass(LibraryDestination.serializer())
		subclass(LicensesDestination.serializer())
		subclass(PaywallDestination.serializer())
		subclass(RecipeCookingDestination.serializer())
		subclass(RecipeDetailsDestination.serializer())
		subclass(SearchDestination.serializer())
	}
}
