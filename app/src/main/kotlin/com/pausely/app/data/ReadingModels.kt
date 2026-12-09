package com.pausely.app.data

import androidx.annotation.StringRes
import com.pausely.app.R

/**
 * نموذج قسم القراءة بعد ما بقى رف روابط بس: مصدر + حالته، ومفيش أي عنصر كتاب
 * أو نص أو فصول في التطبيق. البحث الشبكي والتحميل اتشالوا مع
 * `ReadingRepository`، والوصول للمحتوى دايمًا على الموقع الأصلي.
 */

/** نوع المحتوى الغالب في المصدر (كتاب/مانجا/ويب تون...). */
enum class ReadingKind(val key: String, @StringRes val labelRes: Int) {
  Book("book", R.string.reading_kind_book),
  Novel("novel", R.string.reading_kind_novel),
  Manga("manga", R.string.reading_kind_manga),
  Manhwa("manhwa", R.string.reading_kind_manhwa),
  Webtoon("webtoon", R.string.reading_kind_webtoon),
  Comic("comic", R.string.reading_kind_comic),
  Education("education", R.string.reading_kind_education),
  Audiobook("audiobook", R.string.reading_kind_audiobook);

  companion object {
    fun fromKey(key: String?): ReadingKind = values().firstOrNull { it.key == key } ?: Book
  }
}

/** طريقة الوصول للمصدر: ربط خارجي دايمًا افتراضيًا لحد ما الحقوق تتأكد. */
enum class ReadingIntegration(val key: String) {
  ExternalLink("external_link"),
  DirectContent("direct_content"),
}

/**
 * حالة مراجعة المصدر زي ما بيعرّفها دليل التنفيذ: المصدر مش معتمد لمجرد إنه
 * في قائمة صاحب المشروع.
 */
enum class ReadingSourceStatus(val key: String, @StringRes val labelRes: Int) {
  PendingReview("PENDING_REVIEW", R.string.reading_source_pending),
  RightsVerified("RIGHTS_VERIFIED", R.string.reading_source_verified),
  LinkOnlyApproved("LINK_ONLY_APPROVED", R.string.reading_source_link_only),
  Rejected("REJECTED", R.string.reading_source_rejected),
  Disabled("DISABLED", R.string.reading_source_disabled),
}

/** مصدر واحد: رابط رسمي + طريقة التكامل + حالة المراجعة + مفتاح التشغيل. */
data class ReadingSource(
  val id: String,
  val name: String,
  val url: String,
  val kind: ReadingKind,
  val integration: ReadingIntegration = ReadingIntegration.ExternalLink,
  val status: ReadingSourceStatus = ReadingSourceStatus.PendingReview,
  /** القسم بيعرض محتوى مجاني بالكامل بس؛ المصادر الجزئية مش بتتفعّل. */
  val freeContentOnly: Boolean = true,
  val enabled: Boolean = true,
) {
  /** اسم النطاق؛ بيتعرض جنب الاسم لأن في مصادر ليها أكتر من مرآة. */
  val host: String
    get() = url.substringAfter("://").substringBefore("/").removePrefix("www.")
}

data class ReadingSourceGroup(
  @StringRes val titleRes: Int,
  @StringRes val noteRes: Int,
  val sources: List<ReadingSource>,
) {
  /** الحالة المشتركة لكل مصادر المجموعة، أو null لما تختلف. */
  val sharedStatus: ReadingSourceStatus?
    get() = sources.map { it.status }.distinct().singleOrNull()
}

/**
 * كتالوج القراءة: المصادر المرشّحة من صاحب المشروع، مجموعة حسب نوع المحتوى.
 * الترتيب هنا هو ترتيب العرض، وإضافة مصدر جديد ما بتحتاجش أي تغيير في الشاشة.
 */
object ReadingCatalog {

  /** خطوة مضغوطة لتعريف مصدر في القائمة؛ الحالة الافتراضية «قيد المراجعة». */
  private fun src(
    id: String,
    name: String,
    url: String,
    kind: ReadingKind = ReadingKind.Book,
  ) = ReadingSource(id = id, name = name, url = url, kind = kind)

  /**
   * المصادر المرشّحة المعتمدة من صاحب المشروع (قسم 2 من دليل Reading Hub).
   *
   * كلها «ربط خارجي» بحالة [ReadingSourceStatus.PendingReview]: وجود المصدر في
   * القائمة مش دليل على إن حقوق التضمين متحققة، فالتطبيق بيفتح الموقع الأصلي
   * بس وما بيستضيفش نصًا ولا فصولًا. لما مصدر يتراجع وتتأكد حقوقه، بيتغيّر
   * `integration`/`status` بتاعه وخلاص — من غير أي تعديل في الشاشة.
   */
  private val sources: List<ReadingSource> =
    listOf(
      // كتب وروايات
      src("libgen-li", "Library Genesis", "https://libgen.li/"),
      src("libgen-vg", "Library Genesis", "https://libgen.vg/"),
      src("libgen-la", "Library Genesis", "https://libgen.la/"),
      src("libgen-bz", "Library Genesis", "https://libgen.bz/"),
      src("libgen-gl", "Library Genesis", "https://libgen.gl/"),
      src("welib", "Welib", "https://welib.st/account"),
      src("zlib-id", "Z-Library", "https://z-lib.id/"),
      src("zlibrary-sk", "Z-Library", "https://z-library.sk/"),
      src("zlib-mx", "Z-Library", "https://z-lib.mx/"),
      src("zlibrary-bz", "Z-Library", "https://z-library.bz/"),
      src("zlibrary-biz", "Z-Library", "https://z-library.biz/?from=z-access"),
      src("onread", "OnRead", "https://en.onread.com/"),
      // كوميكس
      src("batcave", "Batcave", "https://batcave.biz/", ReadingKind.Comic),
      src("veefriends", "VeeFriends Comics", "https://veefriends.com/comics", ReadingKind.Comic),
      // مانجا ومانهوا وويب تون
      src("bato-onl", "Bato", "https://bato.onl/", ReadingKind.Manga),
      src("bato-co-uk", "Bato", "https://bato1.co.uk/", ReadingKind.Manga),
      src("manganato", "Manganato", "https://livezy.click/manganato/", ReadingKind.Manga),
      src("mangapark", "MangaPark", "https://mangapark.lol/", ReadingKind.Manga),
      src("mangahere", "MangaHere", "https://newm.mangahere.cc/", ReadingKind.Manga),
      src("mangatown", "MangaTown", "https://m.mangatown.com/", ReadingKind.Manga),
      src("mangareader", "MangaReader", "https://mangareader.pro/", ReadingKind.Manga),
      src("webtoons", "WEBTOON", "https://www.webtoons.com/en/", ReadingKind.Webtoon),
    )

  /** مجموعة مصادر بنفس العائلة، مع استثناء أي مصدر متوقف. */
  private fun group(
    @StringRes titleRes: Int,
    @StringRes noteRes: Int,
    kinds: Set<ReadingKind>,
  ) =
    ReadingSourceGroup(
      titleRes = titleRes,
      noteRes = noteRes,
      sources = sources.filter { it.enabled && it.kind in kinds },
    )

  val sourceGroups: List<ReadingSourceGroup> =
    listOf(
      group(
        R.string.reading_group_books,
        R.string.reading_group_books_note,
        setOf(ReadingKind.Book, ReadingKind.Novel),
      ),
      group(
        R.string.reading_group_comics,
        R.string.reading_group_comics_note,
        setOf(ReadingKind.Comic),
      ),
      group(
        R.string.reading_group_webtoons,
        R.string.reading_group_webtoons_note,
        setOf(ReadingKind.Manga, ReadingKind.Manhwa, ReadingKind.Webtoon),
      ),
    )
}
