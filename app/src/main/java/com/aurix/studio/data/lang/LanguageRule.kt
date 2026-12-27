package com.aurix.studio.data.lang

import com.aurix.studio.data.model.UNKNOWN_ARTIST
import java.text.Normalizer

/** The languages Aurix.Studio suggests music in. Anything else plays when it's searched for. */
enum class SuggestLanguage(val label: String, /** Its name as its readers write it. */ val own: String, val searches: List<String>, /** Its best known singers, for Home's artists. */ val singers: List<String>) {
    HINDI("Hindi", "हिन्दी", listOf("latest hindi songs", "bollywood hit songs", "hindi romantic songs", "90s hindi songs", "new bollywood songs", "hindi party songs", "hindi sad songs", "hindi indie songs"),
        listOf("Arijit Singh", "Shreya Ghoshal", "Sonu Nigam", "Neha Kakkar", "Jubin Nautiyal", "Kumar Sanu", "Badshah", "Sunidhi Chauhan", "Udit Narayan", "Anuv Jain", "Darshan Raval", "Alka Yagnik")),
    PUNJABI("Punjabi", "ਪੰਜਾਬੀ", listOf("latest punjabi songs", "punjabi hit songs", "punjabi romantic songs", "punjabi bhangra songs", "new punjabi songs", "punjabi sad songs", "punjabi party songs"),
        listOf("Diljit Dosanjh", "Karan Aujla", "AP Dhillon", "Sidhu Moose Wala", "B Praak", "Guru Randhawa", "Ammy Virk", "Shubh", "Satinder Sartaaj", "Nimrat Khaira", "Harrdy Sandhu", "Jasmine Sandlas")),
    BHOJPURI("Bhojpuri", "भोजपुरी", listOf("latest bhojpuri songs", "bhojpuri hit songs", "pawan singh bhojpuri songs", "khesari lal yadav bhojpuri songs", "new bhojpuri songs", "bhojpuri dj songs", "shilpi raj bhojpuri songs"),
        listOf("Pawan Singh", "Khesari Lal Yadav", "Shilpi Raj", "Neelkamal Singh", "Ritesh Pandey", "Samar Singh", "Dinesh Lal Yadav", "Priyanka Singh", "Arvind Akela Kallu", "Pramod Premi Yadav", "Kalpana Patowary", "Antra Singh Priyanka")),
    HARYANVI("Haryanvi", "हरियाणवी", listOf("latest haryanvi songs", "haryanvi hit songs", "renuka panwar haryanvi songs", "masoom sharma haryanvi songs", "new haryanvi songs", "haryanvi dj songs", "haryanvi ragni"),
        listOf("Masoom Sharma", "Renuka Panwar", "Sapna Choudhary", "Gulzaar Chhaniwala", "Raju Punjabi", "Ruchika Jangid", "Amit Saini Rohtakiya", "Raj Mawar", "Dhanda Nyoliwala", "Khasa Aala Chahar", "Sumit Goswami", "Ajay Hooda")),
}

/** The lists' firsts, then their seconds, and so on, until each has run out. */
internal fun <T> inTurn(lists: List<List<T>>): List<T> = (0 until (lists.maxOfOrNull { it.size } ?: 0)).flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }

enum class LanguageVerdict { YES, NO, UNKNOWN }

/**
 * Whether something is in Hindi, Punjabi, Bhojpuri or Haryanvi, from what YouTube Music gives with it: no service says a
 * song's language, so it goes by its script, a language named in the title, words of these languages written in Latin
 * letters, and who sings it ([known], what [SuggestLanguages] has learned, on top of the artists listed here).
 * Nothing to go by: [LanguageVerdict.UNKNOWN].
 */
object LanguageRule {
    /** Lowercase Latin letters and digits without their marks, one space between words. */
    fun key(s: String): String = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
        .replace(marks, "").replace(notPlain, " ").trim()

    private val marks = Regex("\\p{M}+")
    private val notPlain = Regex("[^\\p{L}\\p{N}]+")

    /**
     * [title] by [artists] (names; more than one may be in a name: "Pritam, Arijit Singh & more"). [card]: YouTube Music's
     * own card, whose words are in the phone's language, so that their being in Devanagari says nothing.
     */
    fun of(title: String, artists: List<String>, card: Boolean = false, known: (String) -> LanguageVerdict = { LanguageVerdict.UNKNOWN }): LanguageVerdict {
        byTitle(title, byScript = !card)?.let { return it }
        val names = artists.flatMap(::names)
        val says = names.map { n -> if (n in ARTISTS) LanguageVerdict.YES else known(n) }
        val written = byTitle(artists.joinToString(" "), byScript = !card)
        return when {
            LanguageVerdict.YES in says -> LanguageVerdict.YES
            written != null -> written
            LanguageVerdict.NO in says -> LanguageVerdict.NO
            sounds(title) -> LanguageVerdict.YES
            else -> LanguageVerdict.UNKNOWN
        }
    }

    /** The artists named in [s], as [key]s. */
    fun names(s: String): List<String> = if (s == UNKNOWN_ARTIST) emptyList() else
        s.split(",", "•", "·", "&", " feat. ", " ft. ", " x ", "|", "…", " and ").map(::key).filter { it.isNotEmpty() && it !in NOT_ARTISTS && !it.first().isDigit() }

    /** What the title alone settles: a language it names, else its script. */
    private fun byTitle(title: String, byScript: Boolean = true): LanguageVerdict? {
        val words = " " + key(title) + " "
        if (OURS.any { " $it " in words }) return LanguageVerdict.YES
        if (OTHERS.any { " $it " in words }) return LanguageVerdict.NO
        if (LOOSELY_OURS.any { " $it " in words }) return LanguageVerdict.YES
        var other = false
        var i = 0
        while (i < title.length) {
            val cp = title.codePointAt(i)
            i += Character.charCount(cp)
            if (!Character.isLetter(cp)) continue
            when (Character.UnicodeScript.of(cp)) {
                Character.UnicodeScript.DEVANAGARI, Character.UnicodeScript.GURMUKHI -> return if (byScript) LanguageVerdict.YES else null
                Character.UnicodeScript.LATIN, Character.UnicodeScript.COMMON, Character.UnicodeScript.INHERITED -> Unit
                else -> other = true
            }
        }
        return if (other) LanguageVerdict.NO else null
    }

    /** Written in Latin letters, but in one of the four languages: one telling word, or two common ones. */
    fun sounds(title: String): Boolean {
        val words = key(title).split(' ')
        return words.any { it in TELLING } || words.count { it in COMMON } >= 2
    }

    /** Apple's genres that are these languages' music, and those that name another of India's. */
    fun ofGenre(genre: String): LanguageVerdict {
        val g = key(genre)
        return when {
            OTHERS.any { " $it " in " $g " } -> LanguageVerdict.NO
            OUR_GENRES.any { " $it " in " $g " } -> LanguageVerdict.YES
            else -> LanguageVerdict.UNKNOWN
        }
    }

    /**
     * What an artist's songs say ([songs]: each title with Apple's genre for it): theirs when a fifth or more are, and no
     * fewer than another Indian language's. Null: no songs to go by.
     */
    fun ofArtist(songs: Map<String, String>): LanguageVerdict? {
        if (songs.isEmpty()) return null
        var ours = 0
        var others = 0
        for ((title, genres) in songs) {
            val says = genres.split('|').map(::ofGenre)
            if (LanguageVerdict.YES in says || (LanguageVerdict.NO !in says && sounds(title))) ours++
            else if (LanguageVerdict.NO in says) others++
        }
        return if (ours > 0 && ours * 5 >= songs.size && ours >= others) LanguageVerdict.YES else LanguageVerdict.NO
    }

    /**
     * Which of the four languages a song is in, where that's said outright: by name in its title, artist or [genre], or by
     * Punjabi's own script. Null: not said (most Hindi film songs don't).
     */
    fun which(title: String, artists: List<String>, genre: String? = null): String? {
        val words = " " + (listOf(title) + artists + listOfNotNull(genre)).joinToString(" ", transform = ::key) + " "
        for ((language, names) in NAMED) if (names.any { " $it " in words }) return language
        if (title.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.GURMUKHI }) return "punjabi"
        return null
    }

    /** The one of the four a song is in: where it's said outright ([which]), else by who sings it. Null: nothing tells. */
    fun language(title: String, artists: List<String>): SuggestLanguage? {
        which(title, artists)?.let { said -> return SuggestLanguage.entries.first { it.name.equals(said, true) } }
        if (byTitle(title) == LanguageVerdict.NO) return null
        return artists.flatMap(::names).firstNotNullOfOrNull { n -> SINGERS.entries.firstOrNull { n in it.value }?.key }
    }

    private val NAMED = listOf(
        "punjabi" to listOf("punjabi", "panjabi", "bhangra", "पंजाबी", "ਪੰਜਾਬੀ"),
        "bhojpuri" to listOf("bhojpuri", "भोजपुरी"),
        "haryanvi" to listOf("haryanvi", "haryanavi", "hariyanvi", "हरियाणवी"),
        "hindi" to listOf("hindi", "bollywood", "हिन्दी", "हिंदी", "बॉलीवुड"),
    ).map { (l, n) -> l to n.map(::key) }

    /** The four languages by name, in English and as a phone in Hindi has them. */
    private val OURS = listOf(
        "hindi", "punjabi", "panjabi", "bhojpuri", "haryanvi", "haryanavi", "hariyanvi", "bollywood", "bhangra", "ghazal", "ghazals",
        "हिन्दी", "हिंदी", "पंजाबी", "भोजपुरी", "हरियाणवी", "बॉलीवुड", "ਪੰਜਾਬੀ",
    ).map(::key)
    private val OTHERS = listOf(
        "tamil", "telugu", "kannada", "malayalam", "marathi", "bengali", "bangla", "gujarati", "odia", "oriya", "assamese", "nepali", "sinhala",
        "kollywood", "tollywood", "mollywood", "sandalwood", "south indian", "carnatic", "rajasthani", "garhwali", "kumaoni", "maithili", "chhattisgarhi", "konkani",
        "sindhi", "pashto", "english", "spanish", "french", "arabic", "korean", "japanese", "chinese", "turkish", "russian", "persian", "indonesian",
        "kpop", "k pop", "j pop", "latin", "latino", "reggaeton", "afrobeats", "espanol",
        "तमिल", "तेलुगु", "तेलुगू", "कन्नड़", "मलयालम", "मराठी", "बंगाली", "बांग्ला", "गुजराती", "उड़िया", "नेपाली", "अंग्रेज़ी", "अंग्रेजी",
    ).map(::key)
    /** Said of these languages' music, but of other Indian languages' too: after [OTHERS]. */
    private val LOOSELY_OURS = listOf("desi", "indian", "hindustani", "bhajan", "bhajans", "aarti", "chalisa", "filmi")
    private val OUR_GENRES = setOf("bollywood", "hindi", "punjabi", "bhangra", "bhojpuri", "haryanvi", "indian pop", "ghazals", "ghazal", "sufi", "hindustani", "qawwali")

    /** Words in a card's small print that aren't artists. */
    private val NOT_ARTISTS = setOf("album", "single", "ep", "song", "video", "playlist", "youtube music", "youtube", "various artists", "more", "auto playlist", "artist", "mix", "radio")

    private val TELLING = setOf(
        // Hindi (and Urdu, as film songs have it)
        "pyar", "pyaar", "ishq", "mohabbat", "mohabbatein", "sanam", "zindagi", "naina", "naino", "nainon", "dilbar", "deewana", "deewani", "diwana", "diwani",
        "tujhe", "mujhe", "tumhe", "tumhare", "tumhari", "tumhara", "humko", "tumko", "tujhko", "mujhko", "hamara", "humara", "kabhi", "kahin", "yahan", "wahan",
        "nahi", "nahin", "kyun", "kyon", "kyunki", "zara", "chahiye", "chahat", "judaai", "judai", "bewafa", "khuda", "khwab", "khwaab", "khwahish", "barsaat",
        "baarish", "saathiya", "sathiya", "saathi", "dhadkan", "chaand", "chandni", "sapna", "sapne", "aankhen", "aankhon", "ankhiyan", "akhiyan", "dulhan", "shaadi",
        "mehndi", "tera", "mera", "tere", "dooriyan", "duniya", "aaja", "chaiyya", "jaaneman", "janam", "kuch", "channa", "mitwa", "humsafar", "galliyan", "galiyan",
        "kesariya", "tumse", "tujhse", "mujhse", "maahi", "ranjha", "raanjha", "heeriye", "dholna", "piya", "saiyaara", "bhagwan", "bholenath",
        // Punjabi
        "kudi", "kudiyan", "munda", "mundeya", "munde", "jatt", "jatti", "jattan", "gabru", "yaar", "yaara", "yaari", "yaarian", "tenu", "mainu", "ohdi", "ohde",
        "naal", "vich", "soniye", "sohniye", "sohneya", "sohni", "gallan", "raatan", "raataan", "patiala", "chunni", "jhanjar", "jhanjran", "lehnga", "lahenga",
        "nachdi", "mutiyar", "sardari", "haaye", "akhian", "kangna",
        // Bhojpuri
        "saiyan", "saiyaan", "saiya", "saiyaji", "balam", "balamua", "kamariya", "bhauji", "odhani", "odhaniya", "lahanga", "jawani", "jawaniya", "nathuniya",
        "lagelu", "hamar", "tohar", "tohra", "rajaji", "bhatar", "jobanwa", "piyawa", "chhath",
        // Haryanvi
        "chhori", "chhora", "tagdi", "ghaghra", "ghagra", "jaat", "jaatni", "haryana", "haryane", "bhartar", "mhara", "mhari", "gaam", "daaman", "choudhar",
    )
    /** Short or shared with other languages' words: two in a title tell. */
    private val COMMON = setOf(
        "dil", "hai", "hain", "ki", "ke", "ko", "mein", "tu", "tum", "hum", "mere", "meri", "teri", "jaan", "jaana", "raat", "kya", "koi", "jab", "tak",
        "nu", "gori", "gora", "maa", "rani", "raja", "sajan", "suit", "gypsy", "ghar", "aankh", "aaj", "kal", "ye", "yeh", "woh", "bhi", "nain", "bahu", "kamar", "laila", "mahi",
    )

    private fun artists(names: String): Set<String> = names.split(',').map { key(it.trim()) }.filter { it.isNotEmpty() }.toSet()

    /** Who sings (or makes) mostly this music, by its language, as [key]s. The rest is learned. */
    private val SINGERS: Map<SuggestLanguage, Set<String>> = mapOf(
        SuggestLanguage.HINDI to artists("""
            Arijit Singh, Shreya Ghoshal, Sonu Nigam, Udit Narayan, Alka Yagnik, Kumar Sanu, Lata Mangeshkar, Asha Bhosle, Kishore Kumar, Mohammed Rafi, Mukesh,
            Manna Dey, Hemant Kumar, Geeta Dutt, Kavita Krishnamurthy, Anuradha Paudwal, Sadhana Sargam, Abhijeet, Abhijeet Bhattacharya, Vinod Rathod, Hariharan, Roop Kumar Rathod,
            Pritam, Vishal-Shekhar, Vishal Dadlani, Shekhar Ravjiani, Sachin-Jigar, Amit Trivedi, Mithoon, Jeet Gannguli, Anu Malik, Nadeem-Shravan, Jatin-Lalit, Himesh Reshammiya,
            Laxmikant-Pyarelal, R.D. Burman, S.D. Burman, Kalyanji-Anandji, Shankar-Jaikishan, Bappi Lahiri, Rajesh Roshan, Tanishk Bagchi, Ankit Tiwari, Amaal Mallik, Armaan Malik, Atif Aslam,
            Rahat Fateh Ali Khan, Nusrat Fateh Ali Khan, Mohit Chauhan, KK, Shaan, Kailash Kher, Sukhwinder Singh, Javed Ali, Papon, Jubin Nautiyal, Darshan Raval, Neha Kakkar, Tony Kakkar,
            Sonu Kakkar, Dhvani Bhanushali, Tulsi Kumar, Palak Muchhal, Monali Thakur, Sunidhi Chauhan, Neeti Mohan, Shilpa Rao, Jonita Gandhi, Asees Kaur, Payal Dev, Stebin Ben, Vishal Mishra,
            Sachet Tandon, Parampara Tandon, Sachet-Parampara, Badshah, Yo Yo Honey Singh, Raftaar, Emiway Bantai, MC Stan, Seedhe Maut, Ikka, Naezy, Anuv Jain, Prateek Kuhad,
            The Local Train, Aditya Rikhari, Jasleen Royal, Lucky Ali, Adnan Sami, Altaf Raja, Jagjit Singh, Chitra Singh, Pankaj Udhas, Ghulam Ali, Mehdi Hassan, Talat Aziz, Anup Jalota,
            Hansraj Raghuwanshi, Gulshan Kumar, Vipin Sachdeva, Javed-Mohsin, Rochak Kohli, Meet Bros., Meet Bros Anjjan, Sajid-Wajid, Salim-Sulaiman, Shankar-Ehsaan-Loy, Sandesh Shandilya, Ismail Darbar,
            Vishal Bhardwaj, Rekha Bhardwaj, Swanand Kirkire, Irshad Kamil, Gulzar, Javed Akhtar, Kumaar, Manoj Muntashir, Amitabh Bhattacharya, Sameer Anjaan, Faheem Abdullah, Arslan Nizami, Madhubanti Bagchi,
            Nikhita Gandhi, Aditi Singh Sharma, Benny Dayal, Nakash Aziz, Dev Negi, Mika Singh, Daler Mehndi, Mamta Sharma, Kanika Kapoor, Harshdeep Kaur, Richa Sharma, Aastha Gill, Millind Gaba, Talwiinder,
        """),
        SuggestLanguage.PUNJABI to artists("""
            Diljit Dosanjh, Sidhu Moose Wala, Karan Aujla, AP Dhillon, Gurinder Gill, Shinda Kahlon, Shubh, Guru Randhawa, Hardy Sandhu, Harrdy Sandhu, B Praak, Jaani, Ammy Virk, Jassie Gill, Babbal Rai,
            Gippy Grewal, Jazzy B, Garry Sandhu, Amrinder Gill, Gurdas Maan, Satinder Sartaaj, Babbu Maan, Sharry Mann, Mankirt Aulakh, Parmish Verma, Kulwinder Billa, Nimrat Khaira, Jasmine Sandlas, Sunanda Sharma,
            Gurlez Akhtar, Kaka, Arjan Dhillon, Prem Dhillon, Tarsem Jassar, Ranjit Bawa, Himmat Sandhu, Cheema Y, Gur Sidhu, Navaan Sandhu, Jordan Sandhu, Jass Manak, Guri, Karan Randhawa, Maninder Buttar, Afsana Khan,
            Miss Pooja, Surjit Bindrakhia, Amar Singh Chamkila, Amarjot, Kuldeep Manak, Yamla Jatt, Asa Singh Mastana, Surinder Kaur, Bohemia, Imran Khan, The PropheC, Panjabi MC, Nirvair Pannu, Sajjan Adeeb, Simiran Kaur Dhadli, Chani Nattan, Sukha, Wazir Patar, Dilpreet Dhillon, Baani Sandhu, Barbie Maan, Desi Crew, Mxrci, Ikky, Sukh-E,
        """),
        SuggestLanguage.BHOJPURI to artists("""
            Pawan Singh, Khesari Lal Yadav, Dinesh Lal Yadav, Dinesh Lal Yadav Nirahua, Nirahua, Ritesh Pandey, Pramod Premi Yadav, Arvind Akela Kallu, Kallu, Shilpi Raj, Antra Singh Priyanka, Antra Singh, Priyanka Singh, Neelkamal Singh, Samar Singh, Ankush Raja, Gunjan Singh, Manoj Tiwari, Ravi Kishan, Kalpana Patowary, Sharda Sinha,
            Indu Sonali, Akshara Singh, Rakesh Mishra, Shivani Singh, Golu Gold, Golu Raja, Tuntun Yadav, Bharat Sharma Vyas, Guddu Rangila, Alka Jha, Mohan Rathore, Khushboo Jain, Khushbu Tiwari KT, Vinay Bihari, Chhote Baba, Rajnish Mishra, Shubham Raj, Vijay Chauhan, Ashish Yadav, Om Jha,
        """),
        SuggestLanguage.HARYANVI to artists("""
            Masoom Sharma, Renuka Panwar, Sapna Choudhary, Raju Punjabi, Ajay Hooda, Gulzaar Chhaniwala, Sumit Goswami, Diler Kharkiya, Amit Saini Rohtakiya, Raj Mawar, MD KD, Fazilpuria, Uttar Kumar, Vishvajeet Choudhary, Surender Romio, Ruchika Jangid, Manisha Sharma, Sandeep Surila, Ndee Kundu, Dhanda Nyoliwala, Khasa Aala Chahar, Mohit Sharma, Pranjal Dahiya, KD Desi Rock, Aman Jaji, Ashu Twinkle, Komal Chaudhary, Somvir Kathurwal, Harjeet Deewana, Kay D,
        """),
    )
    /** Labels that put out songs under their own name, in any of the four. */
    private val LABELS = artists("""
        T-Series, Speed Records, White Hill Music, Desi Music Factory, Desi Melodies, Geet MP3, Wave Music, Worldwide Records Bhojpuri, Sonotek, Zee Music Company, Tips Official, YRF, Shemaroo
    """)
    private val ARTISTS: Set<String> = SINGERS.values.flatten().toSet() + LABELS
}
