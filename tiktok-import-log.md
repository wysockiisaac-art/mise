# TikTok import improvements

Each fix was found by running 37 real TikTok recipe captions through the importer, and each is
covered by a unit test (`app/src/test/java/app/mise/importer/`). Test names below are in
`TikTokCaptionCorpusTest` unless another class is given.

| # | Improvement | Test |
|---|---|---|
| 1 | Inline "1. … 2. … 3. …" steps split into separate steps (only when the numbers run in order) | `inlineNumberedStepsWithFullStops` |
| 2 | `*` used as bullets starts a new ingredient | `asteriskBulletsNonBreakingSpacesAndNoTitle` |
| 3 | `▪️` bullets (with the emoji variation selector) start a new ingredient, leaving no stray character | `squareBulletsLabelledMacrosAndYouNeed` |
| 4 | Non-breaking and thin spaces treated as spaces (they hid in 6 of 37 captions) | `asteriskBulletsNonBreakingSpacesAndNoTitle` |
| 5 | Divider lines ("—————") start a new section | `replyPrefixDividersAndOrdinals` |
| 6 | A new ingredient starts after "!", "." or "," | `lowercaseMethodGluedToLastIngredient` |
| 7 | Mixed amounts ("1 1/2 cups") start a new ingredient | `methodBeforeIngredients` |
| 8 | "1/2 a cup" and "Half a cup" start a new ingredient and read as 0.5 | `youllNeedHeadingWithoutMethodHeading`, `multipackAmounts` |
| 9 | More units: packet, pack, bag, box, jar, bottle, bulb, piece, fillet, cube, pint, quart | `runOnListWithBareCountsAndExtraUnits` |
| 10 | Text inside brackets is never split | `recipeColonHeadingAndMethodGluedToLastIngredient` |
| 11 | No split after "x", "+", "or", "with", "into" ("4 x 400g", "1/3 cup + 2 tbsp") | `capsGroupHeadingsAndLongItemLines` |
| 12 | Bare counts ("1 shallot", "4 bay leaves") start a new ingredient | `runOnListWithBareCountsAndExtraUnits` |
| 13 | A capitalised method verb glued to the last ingredient ("…essence Mix dry…") starts the method | `recipeColonHeadingAndMethodGluedToLastIngredient` |
| 14 | "Recipe:", "Recipe-", "Recipe ⬇️" open the ingredient list, but not "hot pocket recipe👇" | `recipeColonHeadingAndMethodGluedToLastIngredient`, `VideoCaptionImportTest.proseCaptionWithNutritionLine` |
| 15 | "You'll need:", "You need:", "Ingredients you'll need:" open the ingredient list | `youllNeedHeadingWithoutMethodHeading` |
| 16 | An ingredient heading with no method heading: the list ends at the first sentence | `youllNeedHeadingWithoutMethodHeading` |
| 17 | Method written before the ingredients is read in the right order | `methodBeforeIngredients` |
| 18 | Group headings ("FOR THE GRAVY:", "SERVING:", "For the sauce:") split off and kept out of ingredients and steps | `capsGroupHeadingsAndLongItemLines` |
| 19 | Ordinals ("1st layer:") aren't amounts | `replyPrefixDividersAndOrdinals` |
| 20 | Macros separated by bars ("502 Calories \| 49g Protein") read as nutrition | `macrosSeparatedByBarsAndServingsInHeading` |
| 21 | "Protein: 38g Fat: 26g" read correctly (was fat 38g) | `squareBulletsLabelledMacrosAndYouNeed` |
| 22 | A lone figure ("54g of protein") is never an ingredient | `squareBulletsLabelledMacrosAndYouNeed` |
| 23 | Servings from "(for 4 servings)" / "4 servings"; macros found on the first line | `macrosSeparatedByBarsAndServingsInHeading` |
| 24 | A dish name just before the ingredients replaces a chatty first line as the title | `chattyFirstLineGivesWayToDishNameAndShortItemsStay` |
| 25 | Titles cut at emoji-then-chat, first sentence or a long colon; first letter capitalised; "Reply to @user" removed | `titlesLoseEmojiChatAndExtraSentences`, `replyPrefixDividersAndOrdinals` |
| 26 | Ingredient lines tidied: trailing ".", ".(" and emoji | `inlineNumberedStepsWithFullStops` |
| 27 | Short items with no amount ("Salt and pepper", "Spray oil") stay in the list | `chattyFirstLineGivesWayToDishNameAndShortItemsStay` |
| 28 | "4 x 400g cans chopped tomatoes" reads as 4 cans of chopped tomatoes (400g) | `multipackAmounts` |
| 29 | A one-paragraph method of 4+ sentences becomes a step per sentence | `oneParagraphMethodBecomesSentenceSteps` |
| 30 | A video with no recipe in its caption opens for review with title, cover and link instead of failing; dish-name lists aren't read as prose ingredients | `videoWithNoRecipeInCaptionStillOpensForReview`, `dishNameListsAreNotProseIngredients` |
| 31 | A capitalised food glued to a lowercase item ("…oregano Sesame seeds") splits off | `capitalisedFoodGluedToALowercaseItem` |
| 32 | "1 and half packs" / "2 and a half cups" read as 1.5 / 2.5 | `andAHalfAmounts` |
| 33 | A lowercase method glued to the last ingredient ("…chocolate chips cream together…") starts the method | `lowercaseMethodGluedToLastIngredient` |

## Round 2

Found by running 29 more real captions (`TikTokCaptionRound2Test`).

| # | Improvement | Test |
|---|---|---|
| 34 | Prep, cook and total times read ("Prep time: 5 mins", "5 minute prep time + 15 minute cook time"); total = prep + cook when not given | `prepAndCookTimes` |
| 35 | Hashtags become recipe tags, without TikTok and generic ones (#fyp, #foodtok, #recipe…), at most six | `hashtagsBecomeTagsWithoutTikTokOnes` |
| 36 | Keycap step numbers (1️⃣ 2️⃣ 3️⃣) split into steps | `keycapStepNumbersAndLabelledDishName` |
| 37 | A labelled dish name ("Turos Csusza:") or one the first line repeats becomes the title | `keycapStepNumbersAndLabelledDishName`, `dishNameRepeatedFromTheFirstLineAndServesSplitOff` |
| 38 | Capitalised group headings before amounts ("Lamb: 8-10…", "Mint Chimichurri: ½ cup…") split off | `capitalisedGroupHeadingsBeforeAmounts` |
| 39 | "Olive Oil: 1/3 cup" lines become "1/3 cup Olive Oil" so the amount is read | `nameColonAmountAndHeresWhatYouNeed` |
| 40 | "Nutella - 1 Tbsp Cream Cheese - 1 Tbsp" lists read name-then-amount | `nameDashAmountListsAndHashtagInsideASentence` |
| 41 | "Here's what you need:", "Here's how to make it:", "Here's the recipe:" open the ingredient list | `nameColonAmountAndHeresWhatYouNeed`, `heresHowOpensTheList` |
| 42 | "Replying to @user" removed like "Reply to @user" | `replyingToParenthesisedHeadingsAndCookingDirections` |
| 43 | "Sauce (Blend Together):" headings and "Cooking Directions:" recognised | `replyingToParenthesisedHeadingsAndCookingDirections` |
| 44 | An item ends after "to taste", "to serve", "as needed"; the next capitalised word starts a new one | `itemsEndAfterToServe` |
| 45 | A short caption's method on the title line ("…steak. 400 degrees F for 10 minutes, flip…") becomes the step | `shortCaptionKeepsItsMethod` |
| 46 | Items with no number ("Juice of half a lemon", "Pinch of salt", "Handful of parsley") start new lines | `itemsWithNoNumber` |
| 47 | "Serves 4", "Makes 6-8 servings" and time lines split off and kept out of steps | `dishNameRepeatedFromTheFirstLineAndServesSplitOff` |
| 48 | "Ingredients below!" isn't a heading; "Recipe- https://…" and link lines are dropped | `ingredientsBelowAndRecipeLinksAreNotHeadings` |
| 49 | Repeated step numbers (a creator's "…6. 7. 6. 7.") still split | `repeatedStepNumbersStillSplit` |
| 50 | Singular "Ingredient:" heading | `singularHeadingCreditsAndAmountsBeforeBrackets` |
| 51 | Credits ("👩‍🍳: @name", "Recipe by @name") removed | `singularHeadingCreditsAndAmountsBeforeBrackets` |
| 52 | "1 ½ cups" and "2 (32-ounce) packages" start new items | `singularHeadingCreditsAndAmountsBeforeBrackets` |
| 53 | Spanish headings (Ingredientes, Preparación) and units (taza, cucharada, cucharadita, cda, pizca, diente, rama, chorrito) | `spanishHeadingsUnitsAndSentenceItems` |
| 54 | Items written as short sentences ("2 Buenas cebolla. 4 dientes de ajo.") split, but not "12 oz. Bacon" | `spanishHeadingsUnitsAndSentenceItems`, `keycapStepNumbersAndLabelledDishName` |
| 55 | Word fractions: "quarter teaspoon", "Eighth of a teaspoon", "a third cup" | `wordFractionsAndMakesSeveralServings` |
| 56 | "part" as a unit, and amounts straight after an emoji ("try😋 1 part EVOO") | `partsAndAmountsAfterEmoji` |
| 57 | A capitalised food after a two-word food, ignoring single-letter units ("2 T tomato paste Salt and pepper") | `heresHowOpensTheList` |
| 58 | A hashtag inside a sentence keeps its word ("easy #nutella tarts" → "easy nutella tarts") | `nameDashAmountListsAndHashtagInsideASentence` |
| 59 | TikTok's "… Recipes on TikTok" search text removed | `seoTrailerRemoved` |
| 60 | Long titles don't stop inside brackets | `singularHeadingCreditsAndAmountsBeforeBrackets` |
| 61 | "OPTIONAL PINEAPPLE:" headings stay whole; dashed instructions ("-Put everything…") go to the method | `capitalisedHeadingAfterIngredientNameStaysWhole`, `itemsWithNoNumber` |

## Round 3

Found by running 28 real TikTok links through the importer live (`LiveTikTokProbe`, skipped unless
`MISE_LIVE_URLS` names a file of links). Tests in `TikTokCaptionRound3Test` and `SlideRecipesTest`.

| # | Improvement | Test |
|---|---|---|
| 62 | A bare "Recipe" line opens the ingredient list | `bareRecipeHeadingSaltAndPepperAndGluedItems` |
| 63 | "Salt, pepper, and garlic powder" splits off the item before it; "Sub rolls Provolone cheese" splits in two | `bareRecipeHeadingSaltAndPepperAndGluedItems` |
| 64 | Titles: "X Y are one of my favorite…" → "X Y"; "…eat this Creamy Protein Queso" → "Creamy Protein Queso"; cut at "… below" | `bareRecipeHeadingSaltAndPepperAndGluedItems`, `dishNameAfterThisAndBlurbAfterTheMethod`, `dishNameBeforeIsOrAre` |
| 65 | A title starting with a number ("21 Layer Air Fryer Nachos…") isn't the first ingredient | `titleStartingWithANumberIsNotAnIngredient` |
| 66 | A dashed macro list ("Macros: - 560 Calories - 64g Protein…") reads as nutrition, and "(Makes 4 Servings)" isn't a step | `macroListAndBracketedServingsAreNotSteps` |
| 67 | A dashed list of short items with no amounts and no headings is the ingredient list; the dish named just before it is the title | `dashedListWithNoAmountsIsTheIngredients` |
| 68 | "This quick and easy … recipe is so delicious" after the method is dropped | `dishNameAfterThisAndBlurbAfterTheMethod` |
| 69 | A brand mention after a note ("(I used @Ball Park) @Kinder's…") starts a new item; "ct" is a unit ("16ct hot dogs") | `brandMentionAfterANoteAndCountUnit` |
| 70 | TikTok's search words after the hashtags ("#viral  FYP Meal Plan Weeknight Dinners") removed | `searchWordsAfterHashtagsDropped` |
| 71 | Chat with no cooking verb ("If you love onions…", "that simple") isn't a method; the post opens for review instead | `chatIsNotAMethod` |
| 72 | A caption with no title takes the TikTok search suggestion that best matches its hashtags ("French Onion Tortellini", "Fried Pickles") | `untitledCaptionTakesTheBestSearchSuggestion` |
| 73 | A post TikTok withholds (status 10249) says so instead of "no recipe in the description" | `withheldTikTokPostSaysSo` |
| 74 | Linked recipes with prep and cook but no total get total = prep + cook | `linkedRecipeTotalFromPrepAndCook` |
| 75 | A slideshow of several meals (shared heading, dish name per slide) becomes one recipe per slide, reviewed in turn ("Recipe 2 of 4", Skip / Save, next). Headings and names are found by letter size and position, since on-device recognition returns text out of order. Checked on the emulator: 5, 5 and 6 meals with the right names from the three @eatforcheap posts | `SlideRecipesTest` |
| 76 | Slide labels with stray accents from recognition ("Çhicken Nuggets") are read; more store-bought foods known (gravy, provolone, pepperoni…) | `SlideRecipesTest` |
| 77 | A video whose caption has no recipe takes its ingredients (and method sentences) from TikTok's speech-to-text of the video. Checked on 29 live links: empty imports went from 16 to 8 (4 of the 8 are slideshows, read on the device) | `TikTokTranscriptTest.webVttBecomesOneParagraph` |
| 78 | Spoken amounts read: "two tablespoons of flour", "a teaspoon of salt", "half a teaspoon of thyme", "three minced garlic cloves" | `TikTokTranscriptTest.spokenAmountsAreRead` |
| 79 | Foods side by side ("beef" + "broth", "egg" + "noodles") are one ingredient; a food isn't repeated or found again inside a longer one ("oil" after "olive oil"); "had" isn't part of the name | `TikTokTranscriptTest.foodsSideBySideAndRepeatsComeOnce`, `hadIsNotPartOfTheFood` |

Not fixed: run-together hashtags with a stray letter ("#soupseriesf#fallrecipess") give garbled tags.
The right split can't be told apart from real tags such as "#dinnerideas".

Earlier in the same session (before this list): bullets glued to amounts, ingredient-like titles,
ingredients named only in the method, "1)" steps, dashes before amounts, trailing group labels and
leading flag emoji (`VideoCaptionImportTest`).
