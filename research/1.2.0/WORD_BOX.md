# The box of a word (approved on 29 December)

The owner tried 1.2.0 on his phone and asked: why do some meanings not appear, and why is المعنى a list and not a bar? Both come from my first design, not from your work. He approved the pictures `design/screens/4_word_*.png`.
It goes into 1.2.1.

## Why meanings are missing

«المعنى» comes from «السراج في بيان غريب القرآن», which explains only the difficult words. I compared it with all 77,430 words of our text:

| A touched word | About |
|---|---|
| its own meaning | 10 % (7,682 words, 8,649 with a looser comparison) |
| the explanations of **other** words of the ayah | 54 % |
| «لا يوجد هنا شيء في هذا الكتاب.» | 35 % (2,582 of the 6,236 ayat have no entry) |

الإعراب، التصريف and القراءات answered for all 36 words of a random sample.

## The box

- On top the word in خط حفص, under it «سورة البقرة، الآية ٢». Beside it two arrows: right to the word before, left to the word after, also across ayat and pages; the highlight on the page follows. At the first and last word of the Quran the arrow is gone.
- Then a bar with four parts, always in this order and place: المعنى، الإعراب، التصريف، القراءات. No list. The chosen part stays when he goes to another word, until the box is closed. It has the roles of tabs for TalkBack. At 320 dp and 200 % letters it becomes two rows
  of two; no name is cut.
- If the dashboard has one of the books off, its part is not there.
- Then the text, whole, and the name of its book. Below, the buttons as they are: استمع، فاصل، تلوين، تعليق، المزيد. The pause sign and the tajweed rule stay where they are.
- When the box opens, bring all four, the chosen one first, so that changing is instant. Keep what came. One request at a time to each source, as today.
- The box keeps its height while a text loads; it does not jump.

## «المعنى» is never empty

**First the source for all words: task 1 of `research/apk/PROMPT.md`.** What follows is for the words that have no meaning there.

1. **The book explains this word:** only this explanation. An entry can be a phrase («word word: meaning») that holds the touched word: show the phrase, then its meaning. If the word stands twice in the ayah with two entries, take the one of the same turn; if that is not sure, show both.
2. **It does not:** the title «معنى الآية», then the whole text of الميسر for this ayah, and its book. Never call it the meaning of the word.
3. Below, only in case 2 and only if the ayah has entries: «كلمات لها شرح في هذه الآية», each word as a button that goes to that word. An entry whose word is not found in the ayah is shown there with its meaning when pressed.
4. **No internet and not kept yet:** «افتح الإنترنت مرة واحدة لتحميل المعنى» with «حاول مرة أخرى». This is another message than an empty book. Never guess, never take the entry of a neighbour as the meaning.

**Comparing words.** The book writes in ordinary spelling, our text in the Uthmani one. Compare without vowels and signs, with every alif (also the small one) left out on both sides, ى = ي, ة = ه, ؤ ئ ء أ إ آ ٱ alike. A test over the whole Quran with the files of the book: at least
8,600 words find their own meaning, and no word gets an entry that does not hold its letters. Print 50 that are found only by the looser comparison and read them.

## «القراءات»: no signs of the source

The text comes like this: `@ابن كثير/قرأ بصلة هاء الضمير….@باقي الرواة/قرؤوا بقصر الصلة….` and `---{عند الوصل}---`. `SourceText` does not know `@`, `/` and `---`, so they reach the screen, and `{عند الوصل}` gets the brackets of an ayah.

- `@names/text`: the names in the accent colour, under them the text; one block for each.
- `---{عند الوصل}---`: a line, then «عند الوصل» as a small title. Give the part before it no title: the source has none.
- «لا خلاف بين القراء في هذا الموضع» stays as it is.
- Copying and sharing: the same words without the signs. No word is changed or left out: a test compares the words before and after for 200 places.
- Look for other signs in the texts of الإعراب and التصريف and in the whole tab «الكلمة», and tell the owner what you find.

## The full box

The tab «الكلمة» follows the same rules for «المعنى» and «القراءات». Its line of names stays.

## Before you say it is done

Pictures, light and dark, for: a word with a meaning, a word without in an ayah that has entries, a word in an ayah without entries (الإخلاص ١), a phrase, a word with several readings (الفاتحة ٤، الأعراف ١١١), no internet, 200 % letters.
