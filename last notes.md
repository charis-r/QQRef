Since my last notes (19:30), you've edited KamusAlQuran.txt to fix section T.2 a and most of T.2 b. A trial build on a scratch copy still gives 1640 entries, with 24 roots NULL. I updated notes.txt section T.2 and the CLAUDE.md status. quran.db is untouched and nothing is committed.

What you changed:

طَوْقٌ: txt page 1401 now has the start of طَوْقٌ typed from the PDF, in place of the duplicate شَرَعَ/شَرَقَ block. It gets root ط و ق, and only one شَرَقَ is left.
Headings, 9 of 10 done. These now get the right root: بَيْنَ, تَبَرَ, التِّيْهُ, ثَمُدَ, ثُوْرٌ, سَهَرَ, سَاغَ. Two others need a decision (below).
Still to do (all in notes.txt T.2):

سَرَكَ → سَرَطَ is not done yet.
Roots for two of your new headings:
الْبَاءُ now gets ب و ا, the root of بَوَّأَ, which is wrong for "huruf ba'". It should probably have no root, like يَاءٌ. But the override file can't set a root to empty yet; I can add that if you want.
تَتْرَى gets no root. The word table files تَتْرَا (23:44) under و ت ر, and the entry itself says the alif was a wau. I suggest adding the override تَتْرَى = و ت ر.
OCR errors in the new طَوْقٌ text. The worst is the verse {سَيْطَزَقُونَ مَا يَخِلُوا بِهِ}, which should be 3:180 {سَيُطَوَّقُوْنَ مَا بَخِلُوْا بِهٖ}. As typed, its red root-word links can't match. Its translation and several Indonesian words are garbled too; the full list is in the notes.
Meanings in brackets that don't fit the entry text:
تَتْرَى says "mencela" but the text says berturut-turut.
التِّيْهُ says "kebinasaan" but the text says bingung / tersesat.
ثُوْرٌ has a typo: "menghaburkan".
Arabic for you to check. In ثُوْرٌ the edit made two words worse: يَثُوْرُ became يَقُورُ and أَثَرْتُهُ became أَتَرْتُهُ. The old text had both right. There are smaller suggestions for سَاغَ (الْخَلْقِ → الْحَلْقِ), ثَمُدَ and تَبَرَ.
Unchanged from before: the root overrides in T.2 c and d, and the 6 "Kata Artinya" lines in T.2 e (their line numbers are the same).
Then the rebuild: back up to .bak10, rebuild dict, renumber the rowids in notes.txt, regenerate KamusAlQuran.html and qqref.html, then the APK.
I also noticed that headings دین and شکر use the Persian letters ی and ک. Their roots still come out right, so only the headword shown in the app is affected.



