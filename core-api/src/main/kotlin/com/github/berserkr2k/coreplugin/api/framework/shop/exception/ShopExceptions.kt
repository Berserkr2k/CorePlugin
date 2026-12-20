package com.github.berserkr2k.coreplugin.api.framework.shop.exception

import org.bukkit.NamespacedKey

open class ShopRegistrationException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

class DuplicateShopCategoryException(
    val categoryId: NamespacedKey,
    existingNamespace: String,
    newNamespace: String
) : ShopRegistrationException(
    "Category '$categoryId' is already registered by namespace '$existingNamespace'. Namespace '$newNamespace' cannot register duplicate category keys."
)
