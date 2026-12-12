# Changelog

All notable changes to Purecipes are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [0.19.0] - 2026-12-12

### Changed

- Create Recipe now groups each ingredient and step into its own collapsible card so optional fields stay with the item they belong to.
- Nutrition labels now show Salt instead of Sodium when using Metric units.
- Metric unit suggestions in Create Recipe now include teaspoons (tsp) and tablespoons (tbsp).

## [0.18.0] - 2026-11-26

### Changed

- Improved accessibility, large-text layouts, and respect for system reduced-motion settings.
- Refined tablet list-detail layout and navigation rail behavior.
- Search results now appear in a varied order, and search instructions scroll cleanly.

### Fixed

- Home feed refreshes right away on filter changes while keeping Favorites and Recently Viewed unfiltered.
- My Recipes refreshes after recipe edits, and Create Recipe stays clear of the keyboard.

## [0.17.0] - 2026-11-14

### Changed

- Home feed has a denser layout and shows required appliance icons on Recently Viewed, Favorites, and Editorial shelves.
- Expanded dietary labels across recipes for more accurate filtering.

### Fixed

- Tablespoons and teaspoons stay as spoon measures when converting between Metric and Imperial.
- Home shelves keep their horizontal scroll position when navigating back.
- Recipe images stay smoothly clipped when transitioning from a card to recipe details.

## [0.16.0] - 2026-10-22

### Added

- Required kitchen appliances on recipe details, step-by-step cooking, recipe cards, and search filters.
- Appliance selection when creating recipes.

### Changed

- Recipe details screen uses an edge-to-edge layout with smooth transitions and parallax header.
- Home feed filters shelves by saved dietary preferences.

### Fixed

- Improved nutrition matching accuracy for common ingredients.

## [0.15.0] - 2026-10-15

### Added

- Home tab with habit shelves, editorial collections, and full-shelf view.

### Changed

- Edge-to-edge layout with a scrolling navigation bar that returns when scrolling stops.

### Fixed

- Bottom navigation bar no longer covers screen content.
- Create recipe action buttons stay visible above the keyboard.

## [0.14.0] - 2026-10-04

### Changed

- Icons use Material Symbols.

### Fixed

- Tapping Ingredients, Method, or Nutrition scrolls the recipe to that section.
- Nutrition prefers the plain food, such as water or lemon, over a prepared dish that mentions it.
- About no longer repeats Privacy and Terms; they stay under Legal.
- An open cookbook updates when you add a recipe from favourites.
- Settings stays where you scrolled.

## [0.13.0] - 2026-09-22

### Added

- Feature requests in Settings: vote, comment, and filter by status.

### Changed

- Password reset confirms your email, then reminds you to check spam.
- Create account asks you to confirm your password.

### Fixed

- Library, filters, and paste-ingredient text stay put when you rotate the screen.
- Favourites and cookbooks refresh when you save a recipe or change a cookbook.

## [0.12.0] - 2026-09-12

### Changed

- Recipe nutrition: ingredient matches raised from about 13% to above 99%.
- Nutrition cards show which USDA food each estimate uses.

### Fixed

- Create recipe: Add step stays visible above the keyboard.

## [0.11.0] - 2026-08-29

### Added

- First-launch onboarding covering search, filters, cooking, and your library.

### Changed

- Fresh look with a bolder berry palette and clearer cards, chips, and tiles.
- Cook mode: step progress, timers, and a calm finish screen.
- Loading and empty screens use branded placeholders instead of spinners.

## [0.10.0] - 2026-08-23

### Added

- Tablet layouts: navigation rail, list and recipe detail side by side, and multi-column grids.
- Scrollbars on long recipe and cookbook lists.

### Changed

- Create recipe split into sections for basics, ingredients, and steps.
- Ingredient units chosen from a dropdown when adding ingredients.

### Fixed

- You can remove a recipe from a cookbook again.
- Create recipe: grams no longer jump focus; errors show at the bottom of the screen.

## [0.9.0] - 2026-08-17

### Added

- Premium private recipes; delete your recipes from Library.
- Favourite heart on recipe cards.
- After cooking: favourite, share, save to a cookbook, or find more recipes.

### Changed

- Favourites tab is now Library; your recipes open in details with an edit button.
- Email sign-in and create-account are clearer; failures show a better error.

### Fixed

- New steps get focus; drafts survive rotation.
- Name search ignores pantry filters; search updates with favourites.

## [0.8.0] - 2026-08-11

### Changed

- Create recipe redesign: photo in the header, ingredient rows, and numbered cooking steps.
- My recipes now lives under Favourites.
- Sign-in from Favourites or Create recipe opens Account.
- Recipe filters show selections when collapsed; empty pantry links to the Pantry tab.

### Fixed

- Expired sessions clear sign-in and ask you to sign in again.
- Session data is excluded from Android backup to avoid invalid restored sessions.

## [0.7.1] - 2026-07-29

### Fixed

- Google Play uploads are less likely to time out when publishing a release.

## [0.7.0] - 2026-07-28

### Added

- Privacy Policy and Terms of Service links in Settings under Legal.

### Changed

- Release builds use Google Play subscriptions. Monetisation debug overrides are no longer available in release builds.
- Deleting your account also clears favourites, cookbooks, and preferences.

### Fixed

- Search filters no longer stop working intermittently after database errors.
- Pantry ingredient chips respond more quickly when you toggle them.
- Calorie and nutrition recipe filters apply correctly when premium features are unlocked.
- Subscriptions and purchase restore work more reliably on release builds.

## [0.6.1] - 2026-07-18

### Fixed

- Monetisation debug settings now stay applied after you restart the app.
- Required ingredients filter works again when Monetisation debug is set to premium.

## [0.6.0] - 2026-07-17

### Added

- Mark pantry items as required ingredients so every search result contains them.
- See recipes missing only one ingredient when no exact matches are found.
- Free users now see banner and interstitial ads, and paywalls on some Recipe filters.
  - Only the test paywalls are enabled. You can test buying a subscription successfully or unsuccessfully, but this won't remove the paywalls or ads.
  - To remove the paywalls and ads, go to Account/Settings/Monetisation debug, and switch to Subscription/premium and Ads/Off.

### Changed

- Recipe cards are larger and use recipe images as backgrounds, with clearer titles and cuisine and measurement labels.
- Analytics improvements: made Mixpanel working and added events for Google Analytics.
- Improved Crashlytics by adding breadcrumbs to crash reports.

### Fixed

- Favourites update immediately after signing in.
- Network blocks show a friendly error instead of a raw web page.
- Removed unwanted space above screen headers.

## [0.5.0] - 2026-07-03

### Added

- Add your own ingredients in Pantry filters: type any ingredient name, see catalogue matches and typo suggestions, and use it when searching for recipes.
- Sign in with Facebook. Only works for test users added to the approved list on Facebook developer portal until business account is approved.
- About screen in Settings with the app version number.
- Open source licences list, reachable from About.

### Changed

- Debug and staging builds use a differently coloured app icon so you can tell them apart from the standard release build.

## [0.4.0] - 2026-06-20

### Added

- Exclude ingredients from search: mark ingredients as excluded in the Pantry filter tab and hide recipes that use them.
- Optional and alternative ingredients on recipes, shown in recipe details, step-by-step cooking, and when creating or editing recipes.
- Three new ingredients in the catalogue.

### Changed

- Search filters are split into Pantry and Recipe filters tabs for easier navigation.
- Pantry and recipe filter bulk actions are clearer, with select and clear actions inside each expanded section.
- Ingredient groups in filters are reordered for quicker browsing.
- Search tab uses an updated bottom bar icon.

### Fixed

- Recipe details no longer get stuck loading.
- Measurement units update correctly across the app when you change your preferences.
- Ingredient amounts and units display more consistently in recipe details and cooking steps.
- Search hint text truncates cleanly on smaller screens.
- Medium-sized titles use consistent text styling.

## [0.3.1] - 2026-06-08

### Fixed

- Android release builds now include all required app configuration, so tester updates can be distributed successfully.

## [0.3.0] - 2026-06-08

### Added

- Animated splash screen when the app starts.
- Share a recipe from recipe details with a link others can open in Purecipes.
- Share a cookbook from your favorites so others can import it.
- Deep links that open a recipe or import a shared cookbook when you tap a Purecipes link.

### Changed

- Bottom navigation keeps a separate back stack for each tab, so switching tabs restores where you left off.
- Tapping the active tab again returns to that tab's home screen.
- Android back button navigates nested screens more predictably; from other tabs' home screens it returns to Search.

### Fixed

- Favorites list updates automatically when you favorite or unfavorite a recipe elsewhere in the app.
- Search filter and cookbook share links work reliably after sign-in and when reopening the app.

## [0.2.2] - 2026-05-25

### Fixed

- Google Sign-In on distributed Android builds: release builds from CI now receive the Google Web Client ID required for sign-in.

## [0.2.1] - 2026-05-25

### Fixed

- Google Sign-In on distributed Android builds. Release 0.2.0 was built without the Google Web Client ID in CI, which blocked sign-in; CI now supplies that configuration so Google sign-in works again.
- Account screen: general error messages appear at the top so they are easier to notice.

## [0.2.0] - 2026-05-24

### Added

- Nutrition summary on recipe details when data is available (calories, protein, carbohydrates, fat, and more).
- Live nutrition estimate while creating or editing a recipe as you add ingredients.
- Reset your password if you forget your sign-in credentials.
- Delete your account from account settings.
- More ingredient categories for search and recipe filtering.
- Email verification after signing up with email.

### Changed

- Collapsible search bar on the recipe search screen so you can see more results at a glance.
- Redesigned account area with clearer layout and navigation.
- Separate sign-in and registration screens with clearer password rules and field-level error messages.
- Single display name instead of separate first and last name when signing up.
- Password fields include a show/hide toggle.

### Fixed

- Email sign-in and registration reliability, including clearer validation feedback.

## [0.1.0] - 2026-01-01

### Added

- Browse a growing recipe catalog imported from popular cooking websites.
- Sign in with email or Google and manage your account from the account tab.
- Open recipe details with ingredients, steps, and a shortcut to start cooking.
- Follow recipes step by step with manual navigation, progress, timers, and basic read-aloud for steps.
- Search recipes by text with filters for cuisine, difficulty, and cooking time.
- Filter recipes with ingredient chips and tags (diet, meal type, cooking time, and more).
- Save favorites and find them quickly in your personal list.
- Create and edit your own recipes with title, description, steps, and an optional photo.
- Choose imperial or metric measurements, with sensible defaults and recipe display options.
- Push notification support for cross-platform messaging (FCM-based).
- Privacy-conscious analytics to improve the app (with consent where required).
- First build distributed via Google Play internal testing.

### Changed

- Initial public preview on Android (internal testing track).
