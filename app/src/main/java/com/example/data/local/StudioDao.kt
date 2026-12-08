package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface StudioDao {
  @Query("SELECT * FROM animation_projects ORDER BY updatedAt DESC")
  fun observeAllProjects(): Flow<List<AnimationProjectEntity>>

  @Query("SELECT * FROM animation_projects WHERE id = :projectId LIMIT 1")
  fun observeProjectById(projectId: String): Flow<AnimationProjectEntity?>

  @Query("SELECT * FROM animation_projects WHERE id = :projectId LIMIT 1")
  suspend fun getProjectById(projectId: String): AnimationProjectEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertProject(project: AnimationProjectEntity)

  @Update
  suspend fun updateProject(project: AnimationProjectEntity)

  @Query("UPDATE animation_projects SET fps = :fps, updatedAt = :updatedAt WHERE id = :projectId")
  suspend fun updateProjectFps(projectId: String, fps: Int, updatedAt: Long)

  @Query("UPDATE animation_projects SET updatedAt = :updatedAt WHERE id = :projectId")
  suspend fun touchProject(projectId: String, updatedAt: Long)

  @Query("DELETE FROM animation_projects WHERE id = :projectId")
  suspend fun deleteProjectById(projectId: String)

  @Transaction
  @Query("SELECT * FROM animation_frames WHERE projectId = :projectId ORDER BY orderIndex ASC")
  fun observeFramesWithLayers(projectId: String): Flow<List<FrameWithLayers>>

  @Transaction
  @Query("SELECT * FROM animation_frames WHERE projectId = :projectId ORDER BY orderIndex ASC")
  suspend fun getFramesWithLayers(projectId: String): List<FrameWithLayers>

  @Query("SELECT * FROM animation_frames WHERE projectId = :projectId ORDER BY orderIndex ASC")
  suspend fun getFramesForProject(projectId: String): List<AnimationFrameEntity>

  @Query("SELECT * FROM animation_frames ORDER BY orderIndex ASC")
  fun observeAllFrames(): Flow<List<AnimationFrameEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertFrame(frame: AnimationFrameEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertFrames(frames: List<AnimationFrameEntity>)

  @Update
  suspend fun updateFrames(frames: List<AnimationFrameEntity>)

  @Query("UPDATE animation_frames SET holdCount = :holdCount WHERE id = :frameId")
  suspend fun updateFrameHoldCount(frameId: String, holdCount: Int)

  @Query("UPDATE animation_frames SET thumbnailPath = :thumbnailPath WHERE id = :frameId")
  suspend fun updateFrameThumbnail(frameId: String, thumbnailPath: String?)

  @Query("DELETE FROM animation_frames WHERE id = :frameId")
  suspend fun deleteFrameById(frameId: String)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertLayer(layer: FrameLayerEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertLayers(layers: List<FrameLayerEntity>)

  @Update
  suspend fun updateLayer(layer: FrameLayerEntity)

  @Update
  suspend fun updateLayers(layers: List<FrameLayerEntity>)

  @Query("DELETE FROM frame_layers WHERE id = :layerId")
  suspend fun deleteLayerById(layerId: String)
}
