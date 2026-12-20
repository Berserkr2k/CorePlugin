package com.github.berserkr2k.coreplugin.api.framework.item.exception

import org.bukkit.NamespacedKey

/**
 * Thrown when attempting to register a custom item definition whose [NamespacedKey] is already registered.
 */
class DuplicateCustomItemException(id: NamespacedKey) :
    RuntimeException("Custom item definition with key '$id' is already registered in ItemService!")
