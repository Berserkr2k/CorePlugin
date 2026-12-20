package com.github.berserkr2k.coreplugin.api.core.database

interface DatabaseService {
    fun getDatabase(featureId: String): FeatureDatabase
}
