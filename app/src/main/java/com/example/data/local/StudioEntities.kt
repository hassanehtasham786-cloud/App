package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

enum class CanvasPreset(
  val label: String,
  val subtitle: String,
  val width: Int,
  val height: Int,
) {
  SQUARE_1_1("1:1", "Square • Post", 720, 720),
  PORTRAIT_9_16("9:16", "Reels • Shorts", 720, 1280),
  LANDSCAPE_16_9("16:9", "YouTube • Wide", 1280, 720),
  CLASSIC_4_3("4:3", "Classic Flipbook", 960, 720);

  companion object {
    fun fromDimensions(w: Int, h: Int): CanvasPreset {
      return entries.firstOrNull { it.width == w && it.height == h } ?: SQUARE_1_1
    }
  }
}

@Entity(tableName = "animation_projects")
data class AnimationProjectEntity(
  @PrimaryKey val id: String,
  val title: String,
  val fps: Int,
  val canvasWidth: Int,
  val canvasHeight: Int,
  val backgroundColorArgb: Long,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "animation_frames",
  foreignKeys = [
    ForeignKey(
      entity = AnimationProjectEntity::class,
      parentColumns = ["id"],
      childColumns = ["projectId"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index("projectId"), Index("orderIndex")],
)
data class AnimationFrameEntity(
  @PrimaryKey val id: String,
  val projectId: String,
  val orderIndex: Int,
  val holdCount: Int = 1,
  val thumbnailPath: String? = null,
)

@Entity(
  tableName = "frame_layers",
  foreignKeys = [
    ForeignKey(
      entity = AnimationFrameEntity::class,
      parentColumns = ["id"],
      childColumns = ["frameId"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index("frameId"), Index("projectId")],
)
data class FrameLayerEntity(
  @PrimaryKey val id: String,
  val frameId: String,
  val projectId: String,
  val name: String,
  val layerIndex: Int,
  val isVisible: Boolean = true,
  val opacity: Float = 1f,
  val bitmapPath: String,
)

data class FrameWithLayers(
  @Embedded val frame: AnimationFrameEntity,
  @Relation(parentColumn = "id", entityColumn = "frameId")
  val rawLayers: List<FrameLayerEntity>,
) {
  val layers: List<FrameLayerEntity>
    get() = rawLayers.sortedBy { it.layerIndex }
}

data class ProjectWithStats(
  val project: AnimationProjectEntity,
  val keyframeCount: Int,
  val totalPlaybackFrames: Int,
  val coverThumbnailPath: String?,
) {
  val durationSeconds: Float
    get() = if (project.fps > 0) totalPlaybackFrames.toFloat() / project.fps else 0f
}
