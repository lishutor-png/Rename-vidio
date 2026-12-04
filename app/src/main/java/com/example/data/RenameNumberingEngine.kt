package com.example.data

import com.example.model.BulkRenameConfig
import com.example.model.NumberingStyle
import com.example.model.RenamePreviewItem
import com.example.model.RenameSeparator
import com.example.model.SequentialRenumberPreviewItem
import com.example.model.VideoItem
import java.util.Locale

data class SequentialRenumberPlanResult(
  val items: List<SequentialRenumberPreviewItem>,
  val changedCount: Int,
  val conflicts: List<String>,
)

object RenameNumberingEngine {

  const val TEMP_RENUMBER_PREFIX = "__lish_tmp_"

  private val RESOLUTION_TOKEN_REGEX = Regex("(?i)(?<![A-Za-z0-9])(?:2160|1440|1080|720|480|360)[pi](?![A-Za-z0-9])")
  private val CODEC_TOKEN_REGEX = Regex("(?i)(?<![A-Za-z0-9])(?:4k|8k|x264|x265|h\\.?264|h\\.?265|av1|aac|mp3|60fps|30fps)(?![A-Za-z0-9])")
  private val EXPLICIT_EPISODE_REGEX = Regex("(?i)(?:episode|eps?|ep|part|bagian|bab|sesi|s\\d+e)[-\\s._]*0*(\\d{1,5})(?![0-9])")
  private val NUMERIC_TOKEN_REGEX = Regex("(?<![0-9])0*(\\d{1,8})(?![0-9])")
  private val TRAILING_EPISODE_REGEX = Regex("""[-_\s]0*(\d{1,5})$""")

  fun isTemporaryRenumberName(fileName: String): Boolean {
    return fileName.trim().startsWith(TEMP_RENUMBER_PREFIX, ignoreCase = true)
  }

  fun extractOriginalExtensionWithDot(fileName: String): String {
    val dotIndex = fileName.lastIndexOf('.')
    if (dotIndex <= 0 || dotIndex >= fileName.length - 1) return ""
    return fileName.substring(dotIndex)
  }

  fun formatSequenceNumber(number: Int, digitWidth: Int = 3): String {
    require(number >= 1) { "Nomor urut harus >= 1" }
    val width = digitWidth.coerceIn(1, 6)
    val pattern = "%0${width}d"
    return String.format(Locale.US, pattern, number)
  }

  fun validateBaseName(rawBaseName: String): String? {
    val cleaned = TagValidator.normalizeInput(rawBaseName)
    if (cleaned.isEmpty()) {
      return "Nama file tidak boleh kosong."
    }
    if (cleaned.length > 80) {
      return "Nama file maksimal 80 karakter."
    }
    if (cleaned == "." || cleaned == "..") {
      return "Nama file tidak valid."
    }
    if (isTemporaryRenumberName(cleaned)) {
      return "Nama file tidak boleh menggunakan awalan sistem ($TEMP_RENUMBER_PREFIX)."
    }
    val illegalChars = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')
    if (cleaned.any { it in illegalChars || it.code < 32 || it == '\u007F' }) {
      return "Karakter / \\ : * ? \" < > | tidak diizinkan dalam nama file."
    }
    return null
  }

  data class EpisodeInspectionResult(
    val detectedNumber: Int?,
    val isAmbiguous: Boolean = false,
    val candidateNumbers: List<Int> = emptyList(),
    val note: String? = null,
  )

  /**
   * Smart episode / sequence extractor for existing video filenames.
   * Ignores common video resolutions (e.g., 1080p, 720p, 2160p, 4K) and codec markers (x264, h265).
   * Flags ambiguous filenames (multiple distinct numeric candidates or year-like numbers) for manual check.
   */
  fun inspectEpisodeNumber(fileName: String): EpisodeInspectionResult {
    if (isTemporaryRenumberName(fileName)) {
      return EpisodeInspectionResult(null, isAmbiguous = false, note = "Nama file sementara")
    }
    val baseName = fileName.substringBeforeLast('.', fileName).trim()
    if (baseName.isEmpty()) {
      return EpisodeInspectionResult(null, isAmbiguous = false, note = "Nama file kosong")
    }

    // Strip common codec/resolution tokens so they aren't mistaken for episode numbers
    val cleaned = baseName
      .replace(RESOLUTION_TOKEN_REGEX, " ")
      .replace(CODEC_TOKEN_REGEX, " ")
      .trim()

    // 1) Explicit episode markers take highest priority
    val explicitNums = EXPLICIT_EPISODE_REGEX.findAll(cleaned)
      .mapNotNull { it.groupValues.getOrNull(1)?.toIntOrNull()?.takeIf { n -> n >= 1 } }
      .distinct()
      .toList()
    if (explicitNums.size == 1) {
      return EpisodeInspectionResult(detectedNumber = explicitNums.first(), isAmbiguous = false)
    }
    if (explicitNums.size > 1) {
      return EpisodeInspectionResult(
        detectedNumber = explicitNums.last(),
        isAmbiguous = true,
        candidateNumbers = explicitNums,
        note = "Beberapa kandidat episode (${explicitNums.joinToString(", ")}) — periksa manual",
      )
    }

    // 2) Scan standalone numeric groups
    val allTokenMatches = NUMERIC_TOKEN_REGEX
      .findAll(cleaned)
      .mapNotNull { match ->
        val raw = match.groupValues.getOrNull(1).orEmpty()
        val parsed = raw.toIntOrNull()?.takeIf { it >= 1 } ?: return@mapNotNull null
        // Skip 8-digit compact timestamps like 20240512 unless nothing else exists
        raw to parsed
      }
      .toList()

    val compactCandidates = allTokenMatches
      .filter { (raw, parsed) -> raw.length <= 5 && parsed in 1..99999 }
      .map { it.second }
      .distinct()

    if (compactCandidates.isEmpty()) {
      return EpisodeInspectionResult(
        detectedNumber = null,
        isAmbiguous = false,
        note = "Nomor episode tidak dikenali — isi manual",
      )
    }

    if (compactCandidates.size > 1) {
      val preferred = TRAILING_EPISODE_REGEX.find(cleaned)
        ?.groupValues
        ?.getOrNull(1)
        ?.toIntOrNull()
        ?.takeIf { it >= 1 }
        ?: compactCandidates.last()
      return EpisodeInspectionResult(
        detectedNumber = preferred,
        isAmbiguous = true,
        candidateNumbers = compactCandidates,
        note = "Angka ganda (${compactCandidates.joinToString(", ")}) — mohon periksa",
      )
    }

    val single = compactCandidates.first()
    val rawSingleToken = allTokenMatches.first { it.second == single }.first
    if (rawSingleToken.length == 4 && single in 1900..2099 &&
      !Regex("(?i)(?:vid|video|clip)[-\\s._]*$rawSingleToken").containsMatchIn(cleaned)
    ) {
      return EpisodeInspectionResult(
        detectedNumber = single,
        isAmbiguous = true,
        candidateNumbers = listOf(single),
        note = "Angka 4 digit ($single) mirip tahun — mohon pastikan nomor episode",
      )
    }

    return EpisodeInspectionResult(detectedNumber = single, isAmbiguous = false)
  }

  fun extractEpisodeNumber(fileName: String): Int? {
    return inspectEpisodeNumber(fileName).detectedNumber
  }

  fun extractUsedNumberForTag(fileName: String, tagName: String): Int? {
    if (isTemporaryRenumberName(fileName)) return null
    val cleanTag = tagName.trim()
    if (cleanTag.isEmpty()) return null
    val pattern = Regex(
      pattern = "^${Regex.escape(cleanTag)}[-_\\s]+(\\d+)(?:\\.[^.]+)?$",
      option = RegexOption.IGNORE_CASE,
    )
    val match = pattern.matchEntire(fileName.trim()) ?: return null
    val parsed = match.groupValues[1].toIntOrNull() ?: return null
    return parsed.takeIf { it >= 1 }
  }

  fun buildTargetFileName(
    tagName: String,
    sequenceNumber: Int,
    originalFileName: String,
    separator: RenameSeparator = RenameSeparator.UNDERSCORE,
    digitWidth: Int = 3,
  ): String {
    val cleanTag = TagValidator.normalizeInput(tagName)
    val extWithDot = extractOriginalExtensionWithDot(originalFileName)
    return "$cleanTag${separator.symbol}${formatSequenceNumber(sequenceNumber, digitWidth)}$extWithDot"
  }

  fun hasNameConflict(
    targetFileName: String,
    siblingFileNames: Collection<String>,
  ): Boolean {
    val targetLower = targetFileName.lowercase(Locale.ROOT)
    return siblingFileNames.any { it.lowercase(Locale.ROOT) == targetLower }
  }

  fun detectSequentialGapForTag(tagName: String, taggedVideos: List<VideoItem>): Boolean {
    if (taggedVideos.isEmpty()) return false
    val numbers = taggedVideos.mapNotNull { extractUsedNumberForTag(it.name, tagName) }.sorted()
    if (numbers.isEmpty()) return false
    return numbers.withIndex().any { (idx, num) -> num != idx + 1 }
  }

  fun buildPreviewPlan(
    tagName: String,
    selectedVideos: List<VideoItem>,
    allExistingFolderNames: Collection<String>,
    siblingNamesByParent: Map<String, Set<String>> = emptyMap(),
    historyNewNamesForTag: Collection<String> = emptySet(),
  ): List<RenamePreviewItem> {
    if (selectedVideos.isEmpty()) return emptyList()
    val cleanTag = tagName.trim()

    val usedNumbers = HashSet<Int>()
    allExistingFolderNames.forEach { name ->
      extractUsedNumberForTag(name, cleanTag)?.let { usedNumbers.add(it) }
    }
    siblingNamesByParent.values.forEach { siblings ->
      siblings.forEach { name ->
        extractUsedNumberForTag(name, cleanTag)?.let { usedNumbers.add(it) }
      }
    }
    historyNewNamesForTag.forEach { name ->
      extractUsedNumberForTag(name, cleanTag)?.let { usedNumbers.add(it) }
    }

    val fallbackLowerNames = allExistingFolderNames
      .mapTo(HashSet()) { it.lowercase(Locale.ROOT) }
    val parentLowerNames = siblingNamesByParent.mapValuesTo(HashMap()) { (_, names) ->
      names.mapTo(HashSet()) { it.lowercase(Locale.ROOT) }
    }

    val previews = ArrayList<RenamePreviewItem>(selectedVideos.size)
    for (video in selectedVideos) {
      val parentKey = video.parentDocumentId
      val existingInTargetDir: MutableSet<String> = if (parentKey.isNotEmpty()) {
        parentLowerNames.getOrPut(parentKey) { HashSet(fallbackLowerNames) }
      } else {
        fallbackLowerNames
      }

      var candidateNumber = 1
      var candidateName: String
      while (true) {
        if (candidateNumber !in usedNumbers) {
          candidateName = buildTargetFileName(cleanTag, candidateNumber, video.name)
          val candidateLower = candidateName.lowercase(Locale.ROOT)
          if (candidateLower !in existingInTargetDir) {
            break
          }
        }
        candidateNumber++
      }

      usedNumbers.add(candidateNumber)
      existingInTargetDir.add(candidateName.lowercase(Locale.ROOT))

      previews.add(
        RenamePreviewItem(
          video = video,
          oldName = video.name,
          newName = candidateName,
          allocatedNumber = candidateNumber,
        )
      )
    }
    return previews
  }

  fun buildSequentialRenumberPlan(
    tagName: String,
    orderedVideos: List<VideoItem>,
    siblingDocsByParent: Map<String, List<Pair<String, String>>> = emptyMap(),
    batchToken: String = "renum",
  ): SequentialRenumberPlanResult {
    if (orderedVideos.isEmpty()) {
      return SequentialRenumberPlanResult(emptyList(), 0, emptyList())
    }
    val cleanTag = tagName.trim()
    val participatingDocIds = orderedVideos.mapNotNullTo(HashSet()) {
      it.documentId.takeIf(String::isNotBlank)
    }
    val participatingNamesLower = orderedVideos.mapTo(HashSet()) {
      it.name.lowercase(Locale.ROOT)
    }

    val reservedTempLowerByParent = HashMap<String, MutableSet<String>>()
    val conflicts = ArrayList<String>()
    val items = ArrayList<SequentialRenumberPreviewItem>(orderedVideos.size)
    var changedCount = 0

    for ((index, video) in orderedVideos.withIndex()) {
      val targetNumber = index + 1
      val oldNumber = extractUsedNumberForTag(video.name, cleanTag)
      val extWithDot = extractOriginalExtensionWithDot(video.name)
      val targetName = buildTargetFileName(cleanTag, targetNumber, video.name)
      val hasChange = targetName != video.name

      val parentKey = video.parentDocumentId
      val liveSiblings = siblingDocsByParent[parentKey].orEmpty()

      if (hasChange) {
        changedCount++
        val externalConflict = liveSiblings.firstOrNull { (siblingDocId, siblingName) ->
          val isParticipating = if (siblingDocId.isNotBlank() && participatingDocIds.isNotEmpty()) {
            siblingDocId in participatingDocIds
          } else {
            siblingName.lowercase(Locale.ROOT) in participatingNamesLower
          }
          !isParticipating && siblingName.equals(targetName, ignoreCase = true)
        }
        if (externalConflict != null) {
          conflicts.add(
            "Konflik nama: \"$targetName\" sudah digunakan oleh file lain di luar daftar (${externalConflict.second})."
          )
        }
      }

      val usedInParentLower = reservedTempLowerByParent.getOrPut(parentKey) {
        liveSiblings.mapTo(HashSet()) { it.second.lowercase(Locale.ROOT) }.apply {
          addAll(participatingNamesLower)
        }
      }
      var attempt = 0
      var tempName: String
      while (true) {
        val suffix = if (attempt == 0) "" else "_$attempt"
        tempName = "${TEMP_RENUMBER_PREFIX}${batchToken}_${formatSequenceNumber(targetNumber)}$suffix$extWithDot"
        val lower = tempName.lowercase(Locale.ROOT)
        if (lower !in usedInParentLower && !lower.equals(targetName, ignoreCase = true)) {
          usedInParentLower.add(lower)
          break
        }
        attempt++
      }

      items.add(
        SequentialRenumberPreviewItem(
          video = video,
          oldName = video.name,
          newName = targetName,
          oldNumber = oldNumber,
          newNumber = targetNumber,
          hasChange = hasChange,
          tempName = tempName,
        )
      )
    }

    return SequentialRenumberPlanResult(
      items = items,
      changedCount = changedCount,
      conflicts = conflicts,
    )
  }

  fun buildFlexibleBulkRenamePlan(
    config: BulkRenameConfig,
    siblingDocsByParent: Map<String, List<Pair<String, String>>> = emptyMap(),
    batchToken: String = "bulk",
  ): SequentialRenumberPlanResult {
    val videos = config.targetVideos
    if (videos.isEmpty()) {
      return SequentialRenumberPlanResult(emptyList(), 0, listOf("Tidak ada video yang dipilih."))
    }

    val cleanPrefix = TagValidator.normalizeInput(config.basePrefix)
    val prefixError = validateBaseName(cleanPrefix)
    if (prefixError != null) {
      return SequentialRenumberPlanResult(emptyList(), 0, listOf(prefixError))
    }

    val startNum = config.startNumber.coerceAtLeast(1)
    val digitWidth = config.digitWidth.coerceIn(2, 4)

    val participatingDocIds = videos.mapNotNullTo(HashSet()) { it.documentId.takeIf(String::isNotBlank) }
    val participatingNamesLower = videos.mapTo(HashSet()) { it.name.lowercase(Locale.ROOT) }

    val conflicts = ArrayList<String>()

    // Pre-collect external sibling numbers for PRESERVE_SAFE_NUMBER so new/unnumbered videos stay safe
    val usedNumbersExternally = HashSet<Int>()
    if (config.numberingStyle == NumberingStyle.PRESERVE_SAFE_NUMBER) {
      siblingDocsByParent.values.flatten().forEach { (docId, siblingName) ->
        val isParticipating = docId.isNotBlank() && docId in participatingDocIds
        if (!isParticipating) {
          extractUsedNumberForTag(siblingName, cleanPrefix)?.let { usedNumbersExternally.add(it) }
        }
      }
      // Also reserve numbers already held by participating videos
      videos.forEach { video ->
        (extractUsedNumberForTag(video.name, cleanPrefix) ?: extractEpisodeNumber(video.name))
          ?.let { usedNumbersExternally.add(it) }
      }
    }

    val episodeDraftByUri = config.episodeDrafts.associateBy { it.video.uriString }
    val reservedTargetNamesByParent = HashMap<String, MutableSet<String>>()
    val reservedTempLowerByParent = HashMap<String, MutableSet<String>>()
    val items = ArrayList<SequentialRenumberPreviewItem>(videos.size)
    var changedCount = 0

    for ((index, video) in videos.withIndex()) {
      val existingEpisode = extractUsedNumberForTag(video.name, cleanPrefix)
        ?: extractEpisodeNumber(video.name)

      val targetNumber: Int = when (config.numberingStyle) {
        NumberingStyle.SEQUENTIAL_FROM_START -> startNum + index
        NumberingStyle.KEEP_ORIGINAL_EPISODE -> {
          val draft = episodeDraftByUri[video.uriString]
          val manualParsed = draft?.manualNumberInput?.trim()?.toIntOrNull()
          val resolved = manualParsed ?: draft?.detectedEpisodeNumber ?: existingEpisode
          if (resolved == null || resolved < 1) {
            conflicts.add(
              "Nomor episode untuk \"${video.name}\" belum teridentifikasi atau tidak valid (harus >= 1)."
            )
            0
          } else {
            resolved
          }
        }
        NumberingStyle.PRESERVE_SAFE_NUMBER -> {
          if (existingEpisode != null && existingEpisode >= 1) {
            existingEpisode
          } else {
            var candidate = startNum
            while (candidate in usedNumbersExternally) {
              candidate++
            }
            usedNumbersExternally.add(candidate)
            candidate
          }
        }
      }

      if (targetNumber < 1) continue

      val extWithDot = extractOriginalExtensionWithDot(video.name)
      val targetName = buildTargetFileName(
        tagName = cleanPrefix,
        sequenceNumber = targetNumber,
        originalFileName = video.name,
        separator = config.separator,
        digitWidth = digitWidth,
      )
      val hasChange = targetName != video.name

      val parentKey = video.parentDocumentId
      val targetLower = targetName.lowercase(Locale.ROOT)
      val batchSeenInParent = reservedTargetNamesByParent.getOrPut(parentKey) { HashSet() }
      if (!batchSeenInParent.add(targetLower)) {
        conflicts.add(
          "Terdapat nomor/nama target ganda dalam batch: \"$targetName\". Pastikan setiap video memiliki nomor berbeda."
        )
      }

      val liveSiblings = siblingDocsByParent[parentKey].orEmpty()
      if (hasChange) {
        changedCount++
        val externalConflict = liveSiblings.firstOrNull { (siblingDocId, siblingName) ->
          val isParticipating = if (siblingDocId.isNotBlank() && participatingDocIds.isNotEmpty()) {
            siblingDocId in participatingDocIds
          } else {
            siblingName.lowercase(Locale.ROOT) in participatingNamesLower
          }
          !isParticipating && siblingName.equals(targetName, ignoreCase = true)
        }
        if (externalConflict != null) {
          conflicts.add(
            "Konflik nama: \"$targetName\" sudah digunakan oleh file lain di folder (${externalConflict.second})."
          )
        }
      }

      val usedInParentLower = reservedTempLowerByParent.getOrPut(parentKey) {
        liveSiblings.mapTo(HashSet()) { it.second.lowercase(Locale.ROOT) }.apply {
          addAll(participatingNamesLower)
        }
      }
      var attempt = 0
      var tempName: String
      while (true) {
        val suffix = if (attempt == 0) "" else "_$attempt"
        tempName = "${TEMP_RENUMBER_PREFIX}${batchToken}_${formatSequenceNumber(index + 1)}$suffix$extWithDot"
        val lower = tempName.lowercase(Locale.ROOT)
        if (lower !in usedInParentLower && !lower.equals(targetName, ignoreCase = true)) {
          usedInParentLower.add(lower)
          break
        }
        attempt++
      }

      items.add(
        SequentialRenumberPreviewItem(
          video = video,
          oldName = video.name,
          newName = targetName,
          oldNumber = existingEpisode,
          newNumber = targetNumber,
          hasChange = hasChange,
          tempName = tempName,
        )
      )
    }

    return SequentialRenumberPlanResult(
      items = items,
      changedCount = changedCount,
      conflicts = conflicts,
    )
  }
}
