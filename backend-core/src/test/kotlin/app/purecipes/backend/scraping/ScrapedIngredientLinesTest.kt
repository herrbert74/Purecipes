package app.purecipes.backend.scraping

import kotlin.test.Test

class ScrapedIngredientLinesTest {

	data class IngredientTestCase(
		val description: String,
		val input: String,
		val expected: String?,
	)

	data class SplitTestCase(
		val description: String,
		val input: String,
		val expected: List<String>,
	)

	fun assertEquals(description: String, expected: String?, actual: String?) {
		if (expected != actual) {
			error("FAIL [$description]: expected '$expected', got '$actual'")
		}
	}

	fun assertSplitEquals(description: String, expected: List<String>, actual: List<String>) {
		if (expected != actual) {
			error("FAIL [$description]: expected $expected, got $actual")
		}
	}

	fun runSanitizeTests(cases: List<IngredientTestCase>) {
		cases.forEach { case ->
			val actual = sanitizeIngredientLine(case.input)?.text
			assertEquals(case.description, case.expected, actual)
		}
	}

	fun runNormalizeIngredientTextTests(cases: List<IngredientTestCase>) {
		cases.forEach { case ->
			val actual = normalizeIngredientText(case.input)
			assertEquals("normalizeIngredientText: ${case.description}", case.expected, actual)
		}
	}

	fun runSplitTests(cases: List<SplitTestCase>) {
		cases.forEach { case ->
			val actual = splitIngredientLine(case.input)
				.mapNotNull { sanitizeIngredientLine(it)?.text }
			assertSplitEquals(case.description, case.expected, actual)
		}
	}

	val sanitizeCases = listOf(
		IngredientTestCase(
			description = "normalizes glac é to glacé",
			input = "225 g glac é pineapple",
			expected = "225 g glacé pineapple",
		),
		IngredientTestCase(
			description = "normalizes glac to glacé",
			input = "225 g glac pineapple",
			expected = "225 g glacé pineapple",
		),
		IngredientTestCase(
			description = "normalizes ttbsp typo to tbsp",
			input = "3 ttbsp finely-chopped crystallized ginger",
			expected = "3 tbsp finely-chopped crystallized ginger",
		),
		IngredientTestCase(
			description = "adds space between grams and quantity",
			input = "60g Gruyère",
			expected = "60 g Gruyère",
		),
		IngredientTestCase(
			description = "adds space between tbsp and quantity",
			input = "2tbsp Chipotle Paste",
			expected = "2 tbsp Chipotle Paste",
		),
		IngredientTestCase(
			description = "leaves already spaced quantity unchanged",
			input = "2 tbsp olive oil",
			expected = "2 tbsp olive oil",
		),
		IngredientTestCase(
			description = "leaves non-measurement ingredients unchanged",
			input = "6 carrots",
			expected = "6 carrots",
		),
		IngredientTestCase(
			description = "adds space for fractional cup quantities",
			input = "1/2cup flour",
			expected = "1/2 cup flour",
		),
		IngredientTestCase(
			description = "adds space for milliliter quantities",
			input = "500ml water",
			expected = "500 ml water",
		),
		IngredientTestCase(
			description = "adds space before trailing punctuation",
			input = "250g, peeled and diced onions",
			expected = "250 g, peeled and diced onions",
		),
		IngredientTestCase(
			description = "fixes multiple measurements in one line",
			input = "60g butter and 30g sugar",
			expected = "60 g butter and 30 g sugar",
		),
		IngredientTestCase(
			description = "filters heading-like lines",
			input = "For the sauce:",
			expected = null,
		),
		IngredientTestCase(
			description = "filters solution for boiling heading",
			input = "Honey Solution for Boiling",
			expected = null,
		),
		IngredientTestCase(
			description = "filters optional percentage lines",
			input = "optional 0.34% ground cardamom, cinnamon, or ginger",
			expected = null,
		),
		IngredientTestCase(
			description = "filters all of the assembly lines",
			input = "All of the sweet stiff levain",
			expected = null,
		),
		IngredientTestCase(
			description = "strips trailing asterisk note marker",
			input = "1/2 tsp ground mahlep (1-2 tsp) *",
			expected = "1/2 tsp ground mahlep (1-2 tsp)",
		),
		IngredientTestCase(
			description = "filters equipment-like lines",
			input = "Large mixing bowl",
			expected = null,
		),
		IngredientTestCase(
			description = "restores float artifact one third to fraction",
			input = "0.33333334326744 cup strong brewed coffee or espresso",
			expected = "1/3 cup strong brewed coffee or espresso",
		),
		IngredientTestCase(
			description = "restores float artifact two thirds to fraction",
			input = "0.666666668653488 cup all-purpose flour",
			expected = "2/3 cup all-purpose flour",
		),
		IngredientTestCase(
			description = "restores simple imperial decimals to fractions",
			input = "0.75 teaspoon ground mace",
			expected = "3/4 teaspoon ground mace",
		),
		IngredientTestCase(
			description = "restores mixed number decimals to fractions",
			input = "1.5 cup chopped nuts",
			expected = "1 1/2 cup chopped nuts",
		),
		IngredientTestCase(
			description = "leaves non-standard decimals unchanged",
			input = "1.7 cups water",
			expected = "1.7 cups water",
		),
		IngredientTestCase(
			description = "leaves existing fraction notation unchanged",
			input = "2/3 cup sugar",
			expected = "2/3 cup sugar",
		),
		IngredientTestCase(
			description = "adds space before everyday capitalized units",
			input = "12Rasher smoked streaky bacon",
			expected = "12 Rasher smoked streaky bacon",
		),
		IngredientTestCase(
			description = "adds space before everyday unit words",
			input = "1Knob butter",
			expected = "1 Knob butter",
		),
		IngredientTestCase(
			description = "adds space before bulb sprig and stalk units",
			input = "1Bulb garlic, 3Sprig thyme and 3Stalk celery",
			expected = "1 Bulb garlic, 3 Sprig thyme and 3 Stalk celery",
		),
		IngredientTestCase(
			description = "adds space before bag and handful units",
			input = "3Bag spinach and 1Handful parsley",
			expected = "3 Bag spinach and 1 Handful parsley",
		),
		IngredientTestCase(
			description = "adds space before metric length units",
			input = "3cm piece ginger",
			expected = "3 cm piece ginger",
		),
		IngredientTestCase(
			description = "does not split quantity from ingredient name without boundary",
			input = "250gonions, diced",
			expected = "250gonions, diced",
		),
		IngredientTestCase(
			description = "filters dough conditioners like ascorbic acid / vitamin c",
			input = "OPTIONAL: 1 pinch ascorbic acid (Vitamin C)",
			expected = null,
		),
		IngredientTestCase(
			description = "parses optional ingredient with quantity as optional ingredient",
			input = "OPTIONAL: 1 pinch salt",
			expected = "1 pinch salt",
		),
		IngredientTestCase(
			description = "filters first dough structural heading",
			input = "First Dough",
			expected = null,
		),
		IngredientTestCase(
			description = "filters second dough structural heading",
			input = "Second Dough",
			expected = null,
		),
		IngredientTestCase(
			description = "filters lye bath structural heading",
			input = "Lye Bath",
			expected = null,
		),
		IngredientTestCase(
			description = "filters timing and scale instruction notes",
			input =
				"~36 hours Time(Note that volumetric measures are inherently " +
					"inaccurate - especially for flour where 1 cup is going to be " +
					"a very different amount of flour for you and for me and even " +
					"for you one time vs. another time. You should get a scale.)",
			expected = null,
		),
		IngredientTestCase(
			description = "filters baker percentages note",
			input = "Baker's Percentages",
			expected = null,
		),
		IngredientTestCase(
			description = "strips prep label from optional ingredient",
			input = "optional egg wash: 1 egg beaten",
			expected = "1 egg beaten",
		),
		IngredientTestCase(
			description = "drops scaled dough heading",
			input = "Dough for 4 breakfast pizzas * see notes for scaling tips",
			expected = null,
		),
		IngredientTestCase(
			description = "filters equipment structural heading",
			input = "Equipment",
			expected = null,
		),
		IngredientTestCase(
			description = "filters uppercase equipment structural heading",
			input = "EQUIPMENT",
			expected = null,
		),
		IngredientTestCase(
			description = "filters pastry structural heading",
			input = "Pastry",
			expected = null,
		),
		IngredientTestCase(
			description = "filters to finish structural heading",
			input = "To finish",
			expected = null,
		),
		IngredientTestCase(
			description = "filters to serve structural heading",
			input = "To serve",
			expected = null,
		),
		IngredientTestCase(
			description = "preserves vulgar fraction spice ingredient line",
			input = "- ½ tsp ground all spice",
			expected = "½ tsp ground all spice",
		),
		IngredientTestCase(
			description = "filters bamboo skewers",
			input = "16 bamboo skewers",
			expected = null,
		),
		IngredientTestCase(
			description = "filters colourful paper straws",
			input = "12 colourful paper straws",
			expected = null,
		),
		IngredientTestCase(
			description = "filters pudding rings",
			input = "4 pudding rings",
			expected = null,
		),
		IngredientTestCase(
			description = "filters biscuit cutter",
			input = "A 2½\"-diameter biscuit cutter",
			expected = null,
		),
	)

	val normalizeTextCases = listOf(
		IngredientTestCase(
			description = "parenthesizes soaked-in clause",
			input = "80g raisins, soaked in 120 ml water - or - 60 ml water + 60 ml rum",
			expected = "80 g raisins (soaked in 120 ml water - or - 60 ml water + 60 ml rum)",
		),
		IngredientTestCase(
			description = "adds space between grams and quantity",
			input = "60g Gruyère",
			expected = "60 g Gruyère",
		),
		IngredientTestCase(
			description = "restores float artifact two thirds to fraction",
			input = "0.666666668653488 cup all-purpose flour",
			expected = "2/3 cup all-purpose flour",
		),
		IngredientTestCase(
			description = "leaves heading-like text unchanged",
			input = "For the sauce:",
			expected = "For the sauce:",
		),
		IngredientTestCase(
			description = "strips trailing Sainsbury's brand",
			input = "250g bag young spinach by Sainsbury's",
			expected = "250 g bag young spinach",
		),
		IngredientTestCase(
			description = "strips curly-apostrophe Sainsbury’s brand",
			input = "250 g pack closed cup chestnut mushrooms by Sainsbury’s, quartered",
			expected = "250 g pack closed cup chestnut mushrooms, quartered",
		),
		IngredientTestCase(
			description = "leaves trailing list commas untouched without brands",
			input = "14 ounces similar dark greens, such as beet greens, swiss chard,",
			expected = "14 ounces similar dark greens, such as beet greens, swiss chard,",
		),
		IngredientTestCase(
			description = "strips Tesco brand suffix",
			input = "1 tin chopped tomatoes Tesco",
			expected = "1 tin chopped tomatoes",
		),
		IngredientTestCase(
			description = "strips bare Sainsbury leftover token",
			input = "extra virgin olive oil sainsbury",
			expected = "extra virgin olive oil",
		),
	)

	val splitCases = listOf(
		SplitTestCase(
			description = "splits concatenated ingredients after parenthetical note",
			input = "2 to 4 thick slices ripe tomato (see note)2 oil-packed anchovy fillets",
			expected = listOf(
				"2 to 4 thick slices ripe tomato (see note)",
				"2 oil-packed anchovy fillets",
			),
		),
		SplitTestCase(
			description = "splits concatenated ingredients and adds spaces",
			input = "flour60g butter2tbsp",
			expected = listOf("flour", "60 g butter", "2 tbsp"),
		),
		SplitTestCase(
			description = "joins trailing or with the next line",
			input = "1 pound melting cheese such as queso Chihuahua or\nMozzarella, shredded",
			expected = listOf(
				"1 pound melting cheese such as queso Chihuahua or Mozzarella, shredded",
			),
		),
	)

	fun runGroupProcessingTests() {
		val input = listOf(
			ProcessedScrapedIngredient("Dough for 4 breakfast pizzas * see notes for scaling tips"),
			ProcessedScrapedIngredient("300 grams flour"),
			ProcessedScrapedIngredient("First Dough"),
			ProcessedScrapedIngredient("240 g high gluten flour"),
			ProcessedScrapedIngredient("Second Dough"),
			ProcessedScrapedIngredient("All of the First Dough"),
			ProcessedScrapedIngredient("OPTIONAL: 1 pinch salt"),
			ProcessedScrapedIngredient(
				"~36 hours Time(Note that volumetric measures are inherently inaccurate - you should get a scale.)",
			),
			ProcessedScrapedIngredient("YEAST"),
			ProcessedScrapedIngredient("3 grams instant yeast (1 tsp)"),
			ProcessedScrapedIngredient("Equipment"),
			ProcessedScrapedIngredient("A 24 cm pie plate"),
			ProcessedScrapedIngredient("Baking tray"),
		)
		val groups = processStoredScrapedIngredientGroups(null, input)
		if (groups.size != 4) {
			error("Expected 4 groups, got ${groups.size}")
		}
		if (groups[0].first != "Dough for 4 breakfast pizzas") {
			error("Expected group 0 name 'Dough for 4 breakfast pizzas', got '${groups[0].first}'")
		}
		if (groups[0].second.map { it.text } != listOf("300 grams flour")) {
			error("Unexpected group 0 items: ${groups[0].second}")
		}
		if (groups[1].first != "First Dough") {
			error("Expected group 1 name 'First Dough', got '${groups[1].first}'")
		}
		if (groups[1].second.map { it.text } != listOf("240 g high gluten flour")) {
			error("Unexpected group 1 items: ${groups[1].second}")
		}
		if (groups[2].first != "Second Dough") {
			error("Expected group 2 name 'Second Dough', got '${groups[2].first}'")
		}
		val group2Texts = groups[2].second.map { it.text }
		if (group2Texts != listOf("1 pinch salt")) {
			error("Unexpected group 2 items: ${groups[2].second}")
		}
		val saltReq = groups[2].second.last().requirement
		if (saltReq != "OPTIONAL") {
			error("Expected salt requirement 'OPTIONAL', got '$saltReq'")
		}
		if (groups[3].first != "YEAST") {
			error("Expected group 3 name 'YEAST', got '${groups[3].first}'")
		}
		if (groups[3].second.map { it.text } != listOf("3 grams instant yeast (1 tsp)")) {
			error("Unexpected group 3 items: ${groups[3].second}")
		}

		val contextualRecipeGroups = processRecipeScrapedIngredientGroups(
			groups = listOf(
				null to listOf(
					ProcessedScrapedIngredient("Cauliflower"),
					ProcessedScrapedIngredient("2 cauliflowers"),
					ProcessedScrapedIngredient("2 tbsp vegetable oil"),
					ProcessedScrapedIngredient("Chimichurri"),
					ProcessedScrapedIngredient("1 bunch fresh flat-leaf parsley"),
					ProcessedScrapedIngredient("4 cloves garlic, peeled"),
					ProcessedScrapedIngredient("2 tbsp chimichurri"),
					ProcessedScrapedIngredient("optional: a couple of splashes of Worcestershire sauce"),
					ProcessedScrapedIngredient("Special garnish"),
					ProcessedScrapedIngredient("1 tbsp toasted sesame seeds"),
				),
			),
			context = RecipeHeadingContext(
				recipeTitle = "Chimichurri Cauliflower Steaks with Mashed Sweet Potatoes",
				recipeInstructions = """
					For the cauliflower:
					1. Preheat oven.
					For the chimichurri:
					1. Pulse parsley and garlic.
				""".trimIndent(),
				lineOverridesByRawText = mapOf(
					"Special garnish" to ScrapedLineOverride(
						kind = "heading",
						groupName = "Herb Garnish",
					),
				),
			),
		)
		val expectedContextualGroups = listOf(
			"Cauliflower" to listOf(
				ProcessedScrapedIngredient("2 cauliflowers"),
				ProcessedScrapedIngredient("2 tbsp vegetable oil"),
			),
			"Chimichurri" to listOf(
				ProcessedScrapedIngredient("1 bunch fresh flat-leaf parsley"),
				ProcessedScrapedIngredient("4 cloves garlic, peeled"),
				ProcessedScrapedIngredient("2 tbsp chimichurri"),
				ProcessedScrapedIngredient(
					text = "a couple of splashes of Worcestershire sauce",
					requirement = "OPTIONAL",
				),
			),
			"Herb Garnish" to listOf(
				ProcessedScrapedIngredient("1 tbsp toasted sesame seeds"),
			),
		)
		if (contextualRecipeGroups != expectedContextualGroups) {
			error("Unexpected contextual groups: $contextualRecipeGroups")
		}

	}

	@Test
	fun `sanitizes scraped ingredient lines`() {
		runSanitizeTests(sanitizeCases)
	}

	@Test
	fun `normalizes scraped ingredient text`() {
		runNormalizeIngredientTextTests(normalizeTextCases)
	}

	@Test
	fun `splits concatenated ingredient lines`() {
		runSplitTests(splitCases)
	}

	@Test
	fun `processes stored and contextual ingredient groups`() {
		runGroupProcessingTests()
	}
}
