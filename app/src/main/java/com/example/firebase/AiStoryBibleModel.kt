package com.example.firebase

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class AiStoryBible(
  @DocumentId val id: String = "",
  val userId: String = "",
  val title: String = "",
  val scriptText: String = "",
  val animeStyle: String = "",
  val heroDescription: String = "",
  val villainDescription: String = "",
  val settingDescription: String = "",
  val fps: Int = 12,
  val targetTotalFrames: Int = 240,
  val keyframeCount: Int = 24,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)
