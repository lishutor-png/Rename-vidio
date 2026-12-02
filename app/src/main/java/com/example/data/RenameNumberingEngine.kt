package com.example.data

import com.example.model.RenamePreviewItem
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

  fun isTemporaryRenumberName(fileName: String): Boolean {
    return fileName.trim().startsWith(TEMP_RENUMBER_PREFIX, ignoreCase = true)
  }

  fun extractOriginalExtensionWithDot(fileName: String): String {
    val dotIndex = fileName.lastIndexOf('.')
    if (dotIndex <= 0 || dotIndex >= fileName.length - 1) return ""
    return fileName.substring(dotIndex)
  }

  fun formatSequenceNumber(number: Int): String {
    require(number >= 1) { "Nomor urut harus >= 1" }
    return if (number < 1000) {
      String.format(Locale.US, "%03d", number)
    } else {
      number.toString()
    }
  }

  fun extractUsedNumberForTag(fileName: String, tagName: String): Int? {
    if (isTemporaryRenumberName(fileName)) return null
    val cleanTag = tagName.trim()
    if (cleanTag.isEmpty()) return null
    val pattern = Regex(
      pattern = "^${Regex.escape(cleanTag)}_(\\d+)(?:\\.[^.]+)?$",
      option = RegexOption.IGNORE_CASE,
    )
    val match = pattern.matchEntire(fileName.trim()) ?: return null
    val parsed = match.groupValues[1].toIntOrNull() ?: return null
    return parsed.takeIf { it >= 1 }
  }

  fun buildTargetFileName(tagName: String, sequenceNumber: Int, originalFileName: String): String {
    val cleanTag = tagName.trim()
    val extWithDot = extractOriginalExtensionWithDot(originalFileName)
    return "${cleanTag}_${formatSequenceNumber(sequenceNumber)}$extWithDot"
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
}
