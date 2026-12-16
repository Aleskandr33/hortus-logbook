package com.hortusapp.hortuslogbook

import kotlinx.coroutines.flow.Flow


class PerennialRepository(private val perennialDao: PerennialDao) {
    fun getAllPerennials(): Flow<List<Perennial>> =
        perennialDao.getAllPerennials()


    suspend fun insertPerennial(perennial: Perennial): Long =
        perennialDao.insertPerennial(perennial)

    suspend fun setHarvestCategory(perennialIds: List<Int>, harvestCategoryKey: String?) =
        perennialDao.setHarvestCategory(perennialIds, harvestCategoryKey)

    suspend fun updatePerennial(perennial: Perennial, oldPhotoPath: String? = null) {
        try {
            PhotoUtils.cleanupOldPhoto(oldPhotoPath, perennial.photoPath)
            perennialDao.updatePerennial(perennial)
        } catch (e: Exception) {
            perennial.photoPath?.let { PhotoUtils.deletePhoto(it) }
            throw e
        }
    }

    suspend fun deletePerennial(perennial: Perennial) {
        try {
            perennial.photoPath?.let { PhotoUtils.deletePhoto(it) }
            perennialDao.deletePerennialAndPlacements(perennial)
        } catch (e: Exception) {
            throw e
        }
    }
}