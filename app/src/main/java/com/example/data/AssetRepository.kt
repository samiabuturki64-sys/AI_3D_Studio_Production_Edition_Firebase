package com.example.data

import kotlinx.coroutines.flow.Flow

class AssetRepository(private val assetDao: AssetDao) {
    val allAssets: Flow<List<AssetEntity>> = assetDao.getAllAssets()

    suspend fun insertAsset(asset: AssetEntity): Long {
        return assetDao.insertAsset(asset)
    }

    suspend fun deleteAsset(id: Long) {
        assetDao.deleteAssetById(id)
    }

    suspend fun clearAll() {
        assetDao.clearAllAssets()
    }
}
