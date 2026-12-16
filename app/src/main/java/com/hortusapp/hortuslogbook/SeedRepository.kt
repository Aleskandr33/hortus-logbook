package com.hortusapp.hortuslogbook

import com.hortusapp.hortuslogbook.constants.ProductCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SeedRepository(private val seedDao: SeedDao) {
    fun getAllSeeds(): Flow<List<Seed>> =
        seedDao.getAllSeeds()

    fun getSeedsByCategory(category: ProductCategory): Flow<List<Seed>> =
        seedDao.getSeedsByCategory(category.storageKey)

    fun getAllCategories(): Flow<List<ProductCategory>> =
        seedDao.getAllCategories().map { categoryKeys ->
            categoryKeys.map { ProductCategory.fromStorageKey(it) }
        }

    suspend fun insertSeed(seed: Seed): Long =
        seedDao.insertSeed(seed)

    suspend fun setHarvestCategory(seedIds: List<Int>, harvestCategoryKey: String?) =
        seedDao.setHarvestCategory(seedIds, harvestCategoryKey)

    suspend fun updateSeed(seed: Seed, oldPhotoPath: String? = null) {
        try {
            PhotoUtils.cleanupOldPhoto(oldPhotoPath, seed.photoPath)
            seedDao.updateSeed(seed)
        } catch (e: Exception) {
            seed.photoPath?.let { PhotoUtils.deletePhoto(it) }
            throw e
        }
    }

    suspend fun deleteSeed(seed: Seed) {
        try {
            seed.photoPath?.let { PhotoUtils.deletePhoto(it) }
            seedDao.deleteSeed(seed)
        } catch (e: Exception) {
            throw e
        }
    }
}