#!/usr/bin/env kotlin

@file:Import("ScrapedIngredientLines.kt")

// cache-bust: contextual-headings-v37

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

data class AlternativeTestCase(
	val description: String,
	val input: String,
	val expected: List<String>,
)

fun runAlternativeTests(cases: List<AlternativeTestCase>) {
	cases.forEach { case ->
		val actual = sanitizeIngredientLine(case.input)
			?.let(::expandProcessedAlternatives)
			?.map { ingredient -> ingredient.text }
		if (actual != case.expected) {
			error("FAIL [${case.description}]: expected ${case.expected}, got $actual")
		}
	}
}

val alternativeCases = listOf(
	AlternativeTestCase(
		description = "parses parsley or tarragon",
		input = "parsley or tarragon",
		expected = listOf("parsley", "tarragon"),
	),
	AlternativeTestCase(
		description = "parses shared quantity prefix for alternatives",
		input = "2 tbsp parsley or fresh tarragon",
		expected = listOf("2 tbsp parsley", "2 tbsp fresh tarragon"),
	),
	AlternativeTestCase(
		description = "keeps shared-head mini or regular chocolate chips together",
		input = "2 tablespoons mini or regular chocolate chips, optional",
		expected = listOf("2 tablespoons mini or regular chocolate chips, optional"),
	),
	AlternativeTestCase(
		description = "keeps incomplete shredded poached or chicken together",
		input = "1 1/2 pounds shredded poached or 1 store-bought rotisserie chicken meat",
		expected = listOf(
			"1 1/2 pounds shredded poached or 1 store-bought rotisserie chicken meat",
		),
	),
	AlternativeTestCase(
		description = "keeps plum or Roma tomatoes together",
		input = "4 plum or Roma tomatoes (about 442 g), halved",
		expected = listOf("4 plum or Roma tomatoes (about 442 g), halved"),
	),
	AlternativeTestCase(
		description = "keeps Strong 00 or type 0 flour together",
		input = "50 g Strong 00 or type 0 flour",
		expected = listOf("50 g Strong 00 or type 0 flour"),
	),
	AlternativeTestCase(
		description = "keeps Bottled mineral or spring water together",
		input = "Bottled mineral or spring water (enough to cover fruit)",
		expected = listOf("Bottled mineral or spring water (enough to cover fruit)"),
	),
	AlternativeTestCase(
		description = "keeps White or apple cider vinegar together",
		input = "2 tbsp White or apple cider vinegar",
		expected = listOf("2 tbsp White or apple cider vinegar"),
	),
	AlternativeTestCase(
		description = "keeps Chocolate Chips or Chunks together",
		input = "170 g Chocolate Chips or Chunks",
		expected = listOf("170 g Chocolate Chips or Chunks"),
	),
	AlternativeTestCase(
		description = "keeps Smooth strawberry juice or puree together",
		input = "4 tbsp Smooth strawberry juice or puree",
		expected = listOf("4 tbsp Smooth strawberry juice or puree"),
	),
	AlternativeTestCase(
		description = "keeps finely minced or grated garlic together",
		input = "3 Garlic cloves, finely minced or grated",
		expected = listOf("3 Garlic cloves, finely minced or grated"),
	),
	AlternativeTestCase(
		description = "keeps rolled or flaked oat groats together",
		input = "83 grams rolled or flaked oat groats (1 cup)",
		expected = listOf("83 grams rolled or flaked oat groats (1 cup)"),
	),
	AlternativeTestCase(
		description = "keeps psyllium husk powder or flakes together",
		input = "12 grams psyllium husk powder or flakes (2 Tbsp)",
		expected = listOf("12 grams psyllium husk powder or flakes (2 Tbsp)"),
	),
	AlternativeTestCase(
		description = "keeps tomatoes to cut in half or grate together",
		input = "1-2 juicy, sweet-acidic tomatoes to cut in half or grate",
		expected = listOf("1-2 juicy, sweet-acidic tomatoes to cut in half or grate"),
	),
	AlternativeTestCase(
		description = "keeps quantity specification with or more intact",
		input = "75 grams or more dried currants or raisins (1/2 cup)",
		expected = listOf("75 grams or more dried currants or raisins (1/2 cup)"),
	),
	AlternativeTestCase(
		description = "expands light olive or avocado oil with shared noun suffix",
		input = "65 grams light olive or avocado oil (1/3 cup)",
		expected = listOf(
			"65 grams light olive oil (1/3 cup)",
			"65 grams avocado oil (1/3 cup)",
		),
	),
	AlternativeTestCase(
		description = "keeps Extra dark rye or rice flour together",
		input = "Extra dark rye or rice flour (for dusting)",
		expected = listOf("Extra dark rye or rice flour (for dusting)"),
	),
	AlternativeTestCase(
		description = "keeps wholemeal or seven-grain bread together",
		input = "8–10 slices of wholemeal or seven-grain bread",
		expected = listOf("8–10 slices of wholemeal or seven-grain bread"),
	),
	AlternativeTestCase(
		description = "keeps conversational semicolon alternative list together",
		input = "260-520 grams flour, ideally rye or whole wheat; all purpose or bread flour are fine (2-4 cups)",
		expected = listOf(
			"260-520 grams flour, ideally rye or whole wheat; all purpose or bread flour are fine (2-4 cups)",
		),
	),
	AlternativeTestCase(
		description = "trims hyphens surrounding or in alternative",
		input = "240 g high gluten flour - or - bread flour with added vital wheat gluten",
		expected = listOf(
			"240 g high gluten flour",
			"240 g bread flour with added vital wheat gluten",
		),
	),
	AlternativeTestCase(
		description = "keeps preferably organic or stoneground together",
		input = "250g strong white bread flour preferably organic or stoneground",
		expected = listOf("250 g strong white bread flour preferably organic or stoneground"),
	),
	AlternativeTestCase(
		description = "keeps cut into matchsticks or coarsely grated together",
		input = "2 carrots cut into matchsticks or coarsely grated",
		expected = listOf("2 carrots cut into matchsticks or coarsely grated"),
	),
	AlternativeTestCase(
		description = "keeps available in shops or online together",
		input = "1 tsp kewra (pandan) water available in Asian shops or online",
		expected = listOf("1 tsp kewra (pandan) water available in Asian shops or online"),
	),
	AlternativeTestCase(
		description = "keeps or more if you like together",
		input = "1 tbsp extra virgin olive oil or melted butter or more if you like",
		expected = listOf("1 tbsp extra virgin olive oil or melted butter or more if you like"),
	),
	AlternativeTestCase(
		description = "borrows rasher unit for alternative",
		input = "12 rashers smoked streaky bacon or pancetta",
		expected = listOf("12 rashers smoked streaky bacon", "12 rashers pancetta"),
	),
	AlternativeTestCase(
		description = "borrows shared meat prefix when alternative is a meat cut",
		input = "1 pound lamb leg or shoulder, cut into 3/4-inch cubes",
		expected = listOf("1 pound lamb leg", "1 pound lamb shoulder, cut into 3/4-inch cubes"),
	),
	AlternativeTestCase(
		description = "appends shared cracker noun to first alternative",
		input = "35-40 saltine or other salted crackers",
		expected = listOf("35-40 saltine crackers", "35-40 other salted crackers"),
	),
	AlternativeTestCase(
		description = "keeps frozen ones together with cranberries",
		input = "500 g fresh cranberries (defrosted) or frozen ones",
		expected = listOf("500 g fresh cranberries (defrosted) or frozen ones"),
	),
	AlternativeTestCase(
		description = "borrows wine glasses unit for alternative",
		input = "2 wine glasses of dry white vermouth or dry white wine",
		expected = listOf("2 wine glasses of dry white vermouth", "2 wine glasses of dry white wine"),
	),
	AlternativeTestCase(
		description = "keeps caster or icing sugar together",
		input = "Caster or icing sugar for sprinkling",
		expected = listOf("Caster or icing sugar for sprinkling"),
	),
	AlternativeTestCase(
		description = "keeps icing or caster sugar together",
		input = "Icing or caster sugar for dusting",
		expected = listOf("Icing or caster sugar for dusting"),
	),
	AlternativeTestCase(
		description = "appends shared kosher salt to first alternative for Diamond Crystal",
		input = "1 tsp. Diamond Crystal or 1 ½ tsp. Morton kosher salt",
		expected = listOf("1 tsp. Diamond Crystal kosher salt", "1 ½ tsp. Morton kosher salt"),
	),
	AlternativeTestCase(
		description = "keeps fresh or frozen cranberries with vulgar fraction together",
		input = "1¼ cups fresh or frozen cranberries",
		expected = listOf("1¼ cups fresh or frozen cranberries"),
	),
	AlternativeTestCase(
		description = "keeps low-fat or nonfat buttermilk together",
		input = "1¼ cups (or more) low-fat or nonfat buttermilk",
		expected = listOf("1¼ cups (or more) low-fat or nonfat buttermilk"),
	),
	AlternativeTestCase(
		description = "keeps broken or chopped chocolate baking bar together",
		input = "6 ounces Ghirardelli Semi-Sweet Chocolate baking bar, broken or chopped into 1-inch pieces",
		expected = listOf(
			"6 ounces Ghirardelli Semi-Sweet Chocolate baking bar, broken or chopped into 1-inch pieces",
		),
	),
	AlternativeTestCase(
		description = "appends shared apples noun to first alternative",
		input = "3 large Honeycrisp or Fuji apples",
		expected = listOf("3 large Honeycrisp apples", "3 Fuji apples"),
	),
	AlternativeTestCase(
		description = "keeps ground beef, pork, veal, or any combination together",
		input = "1 pound (450 g) ground beef, pork, veal, or any combination",
		expected = listOf("1 pound (450 g) ground beef, pork, veal, or any combination"),
	),
	AlternativeTestCase(
		description = "keeps flour alternatives with of your choice together",
		input = "165 grams soft white whole wheat flour, or another flour of your choice",
		expected = listOf("165 grams soft white whole wheat flour, or another flour of your choice"),
	),
	AlternativeTestCase(
		description = "splits serial cheese alternatives with and/or",
		input = "4 ounces (115 g) cheddar, provolone, Monterey Jack, " +
			"and/or Muenster cheese, finely shredded (about 1 cup)",
		expected = listOf(
			"4 ounces (115 g) cheddar cheese",
			"4 ounces provolone cheese",
			"4 ounces Monterey Jack cheese",
			"4 ounces Muenster cheese, finely shredded (about 1 cup)",
		),
	),
	AlternativeTestCase(
		description = "keeps packaging can or jar butter beans together",
		input = "400-500 g can or jar butter beans drained",
		expected = listOf("400-500 g can or jar butter beans drained"),
	),
	AlternativeTestCase(
		description = "keeps informal splash or two measurement together",
		input = "Splash or two sesame oil",
		expected = listOf("Splash or two sesame oil"),
	),
	AlternativeTestCase(
		description = "splits second or after homemade or store-bought modifier",
		input = "2 quarts homemade or store-bought low-sodium chicken stock or vegetable stock",
		expected = listOf(
			"2 quarts homemade or store-bought low-sodium chicken stock",
			"2 quarts vegetable stock",
		),
	),
	AlternativeTestCase(
		description = "expands kaiser or bulkie roll without copying kaiser",
		input = "1 kaiser or bulkie roll (see notes)",
		expected = listOf(
			"1 kaiser roll (see notes)",
			"1 bulkie roll (see notes)",
		),
	),
	AlternativeTestCase(
		description = "splits toppings of your choice such as list into three alternatives",
		input = "toppings of your choice, such as cooked bacon chocolate chips, blueberries or peanut butter and jam",
		expected = listOf(
			"cooked bacon chocolate chips",
			"blueberries",
			"peanut butter and jam",
		),
	),
	AlternativeTestCase(
		description = "splits toppings of your choice without comma into three alternatives",
		input = "toppings of your choice such as chopped toasted pecans, small pretzels or crushed candy canes",
		expected = listOf(
			"chopped toasted pecans",
			"small pretzels",
			"crushed candy canes",
		),
	),
	AlternativeTestCase(
		description = "keeps prep clause after comma attached when splitting pasta alternative",
		input = "1 pound (450 g) homemade fresh pasta dough, cut into 1- to 1 1/2–inch wide ribbons " +
			"or store-bought fresh or dried pappardelle",
		expected = listOf(
			"1 pound (450 g) homemade fresh pasta dough, cut into 1- to 1 1/2–inch wide ribbons",
			"1 pound store-bought fresh or dried pappardelle",
		),
	),
	AlternativeTestCase(
		description = "appends shared kale noun when cut or torn follows",
		input = "6 ounces (170 g) lacinato or curly kale, stemmed and cut or torn into roughly 2-inch pieces",
		expected = listOf(
			"6 ounces (170 g) lacinato kale",
			"6 ounces curly kale, stemmed and cut or torn into roughly 2-inch pieces",
		),
	),
	AlternativeTestCase(
		description = "keeps brunoise or small dice as a single ingredient line",
		input = "6 large tomatoes, brunoise or small dice",
		expected = listOf("6 large tomatoes, brunoise or small dice"),
	),
	AlternativeTestCase(
		description = "does not split shop bought into a standalone alternative",
		input = "250 g caramel sauce - homemade, shop bought or Dulce de Leche",
		expected = listOf(
			"250 g caramel sauce - homemade, shop bought",
			"250 g Dulce de Leche",
		),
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
		description = "splits simple unquantified garnish and-pair to serve",
		input = "Fresh coriander and poppadoms to serve",
		expected = listOf(
			"Fresh coriander, to serve",
			"poppadoms, to serve",
		),
	),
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
	SplitTestCase(
		description = "splits salt and freshly ground black pepper",
		input = "Salt and freshly ground black pepper",
		expected = listOf("Salt", "freshly ground black pepper"),
	),
	SplitTestCase(
		description = "splits kosher salt and black pepper to taste",
		input = "Kosher salt and black pepper to taste",
		expected = listOf("Kosher salt", "black pepper"),
	),
	SplitTestCase(
		description = "splits quantified plus clause containing alternatives on both sides",
		input = "1 ounce (30 g) galangal or ginger, peeled and finely chopped, " +
			"plus 1 ounce (30 g) galangal or ginger, cut into 2 pieces, divided (see notes)",
		expected = listOf(
			"1 ounce (30 g) galangal or ginger, peeled and finely chopped",
			"1 ounce (30 g) galangal or ginger, cut into 2 pieces, divided (see notes)",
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

	val overSplitStored = listOf(
		ProcessedScrapedIngredient(
			text = "1 pound (450 g) ground beef, pork, veal,",
			requirement = "ALTERNATIVE",
			alternativeGroupKey = 1,
		),
		ProcessedScrapedIngredient(
			text = "1 pound any combination",
			requirement = "ALTERNATIVE",
			alternativeGroupKey = 1,
		),
	)
	val rejoinedGroups = processStoredScrapedIngredientGroups(null, overSplitStored)
	val rejoinedItems = rejoinedGroups.single().second
	if (rejoinedItems != listOf(
			ProcessedScrapedIngredient(
				text = "1 pound (450 g) ground beef, pork, veal, or any combination",
				requirement = "REQUIRED",
				alternativeGroupKey = null,
			),
		)
	) {
		error("Expected rejoined cluster to collapse to single REQUIRED row, got $rejoinedItems")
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

	val corruptedStored = listOf(
		ProcessedScrapedIngredient("400-500 g can butter", requirement = "ALTERNATIVE", alternativeGroupKey = 1),
		ProcessedScrapedIngredient(
			"400-500 g jar butter beans drained",
			requirement = "ALTERNATIVE",
			alternativeGroupKey = 1
		),
		ProcessedScrapedIngredient("Splash oil", requirement = "ALTERNATIVE", alternativeGroupKey = 2),
		ProcessedScrapedIngredient("two sesame oil", requirement = "ALTERNATIVE", alternativeGroupKey = 2),
		ProcessedScrapedIngredient("2 quarts homemade stock", requirement = "ALTERNATIVE", alternativeGroupKey = 3),
		ProcessedScrapedIngredient(
			"2 store-bought low-sodium chicken stock",
			requirement = "ALTERNATIVE",
			alternativeGroupKey = 3
		),
		ProcessedScrapedIngredient("2 vegetable stock", requirement = "ALTERNATIVE", alternativeGroupKey = 3),
	)
	val repairedItems = processStoredScrapedIngredientGroups(null, corruptedStored).single().second
	val expectedRepaired = listOf(
		ProcessedScrapedIngredient("400-500 g can or jar butter beans drained"),
		ProcessedScrapedIngredient("Splash or two sesame oil"),
		ProcessedScrapedIngredient(
			text = "2 quarts homemade or store-bought low-sodium chicken stock",
			requirement = "ALTERNATIVE",
			alternativeGroupKey = 1,
		),
		ProcessedScrapedIngredient(
			text = "2 quarts vegetable stock",
			requirement = "ALTERNATIVE",
			alternativeGroupKey = 1,
		),
	)
	if (repairedItems != expectedRepaired) {
		error("Expected repaired corrupted clusters $expectedRepaired, got $repairedItems")
	}
}

fun main() {
	runSanitizeTests(sanitizeCases)
	runNormalizeIngredientTextTests(normalizeTextCases)
	runSplitTests(splitCases)
	runAlternativeTests(alternativeCases)
	runGroupProcessingTests()
	println(
		"All ${sanitizeCases.size + normalizeTextCases.size + splitCases.size + alternativeCases.size + 1} " +
			"scraped ingredient line tests passed.",
	)
}

main()
