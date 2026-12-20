package com.github.berserkr2k.coreplugin.infrastructure.regions.gui

import com.github.berserkr2k.coreplugin.api.framework.menu.*
import com.github.berserkr2k.coreplugin.api.framework.item.*
import com.github.berserkr2k.coreplugin.common.ColorUtility
import com.github.berserkr2k.coreplugin.infrastructure.regions.service.RegionManager
import com.github.berserkr2k.coreplugin.api.framework.regions.RegionFlags
import com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.message.PlaceholderContext
import com.github.berserkr2k.coreplugin.infrastructure.regions.RegionMessages
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.bukkit.inventory.ItemStack
import java.util.ArrayList

class RegionFlagEditorGui(
    private val plugin: Plugin,
    private val regionManager: RegionManager,
    private val regionTaskScheduler: com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler,
    private val menuService: com.github.berserkr2k.coreplugin.api.framework.menu.MenuService,
    private val itemBuilderFactory: com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilderFactory,
    private val messageService: com.github.berserkr2k.coreplugin.api.core.message.MessageService
) {

    /**
     * Abre el menú principal de selección de categorías para la región especificada.
     */
    fun openCategorySelection(player: Player, regionId: String) {
        val dto = regionManager.getRegionDTO(regionId)
        if (dto == null) {
            messageService.send(player, RegionMessages.REGION_NOT_FOUND, PlaceholderContext.of("id" to regionId))
            return
        }

        val titleTemplate = messageService.getRawTemplate(RegionMessages.GUI_MAIN_TITLE)
        val builder = menuService.createBuilder()
            .title(ColorUtility.parse(titleTemplate.replace("<id>", dto.id)))
            .slots(27)

        // Rellenar fondo decorativo
        val filler = ItemStack(Material.GRAY_STAINED_GLASS_PANE)
        val fillerMeta = filler.itemMeta
        fillerMeta?.displayName(ColorUtility.parse(" "))
        filler.itemMeta = fillerMeta
        
        val fillerButton = Button.builder().icon(filler).build()
        builder.fill(fillerButton)

        // Colocar las 6 categorías
        val slots = listOf(10, 11, 12, 13, 14, 15)
        RegionFlags.CATEGORIES.forEachIndexed { index, category ->
            if (index >= slots.size) return@forEachIndexed
            val slot = slots[index]

            val iconMat = try {
                Material.valueOf(category.iconMaterial)
            } catch (e: Exception) {
                Material.BOOK
            }

            val categoryDisplayName = messageService.getRawTemplate(RegionMessages.GUI_CATEGORY_DISPLAYNAME).replace("<display_name>", category.displayName)
            val categoryLoreSuffix = messageService.getRawTemplate(RegionMessages.GUI_CATEGORY_LORE_SUFFIX)

            val item = itemBuilderFactory.create(iconMat)
                .name(ColorUtility.parse(categoryDisplayName))
                .lore(
                    listOf(
                        category.description,
                        "",
                        categoryLoreSuffix
                    ).map { ColorUtility.parse(it) }
                )
                .build()

            val btn = Button.builder()
                .icon(item)
                .onClick { p ->
                    p.playSound(p.location, Sound.UI_BUTTON_CLICK, 1.0f, 1.0f)
                    regionTaskScheduler.runAtEntity(p, Runnable {
                        openFlagsList(p, dto.id, category.id)
                    })
                }
                .build()
            builder.button(slot, btn)
        }

        // Botón de salir
        val closeItem = itemBuilderFactory.create(Material.BARRIER)
            .name(ColorUtility.parse(messageService.getRawTemplate(RegionMessages.GUI_CLOSE)))
            .build()
        
        val closeBtn = Button.builder()
            .icon(closeItem)
            .onClick { p ->
                p.playSound(p.location, Sound.BLOCK_LAVA_EXTINGUISH, 1.0f, 1.0f)
                p.closeInventory()
            }
            .build()
        builder.button(22, closeBtn)

        builder.build().open(player)
    }

    /**
     * Abre el menú de edición de banderas para una categoría específica de la región.
     */
    fun openFlagsList(player: Player, regionId: String, categoryId: String) {
        val dto = regionManager.getRegionDTO(regionId)
        if (dto == null) {
            messageService.send(player, RegionMessages.REGION_NOT_FOUND, PlaceholderContext.of("id" to regionId))
            return
        }

        val category = RegionFlags.CATEGORIES.firstOrNull { it.id == categoryId } ?: return

        val flagsTitle = messageService.getRawTemplate(RegionMessages.GUI_FLAGS_TITLE)
            .replace("<display_name>", category.displayName)
            .replace("<id>", dto.id)
        val builder = menuService.createBuilder()
            .title(ColorUtility.parse(flagsTitle))
            .slots(45)

        // Rellenar fondo decorativo
        val filler = ItemStack(Material.GRAY_STAINED_GLASS_PANE)
        val fillerMeta = filler.itemMeta
        fillerMeta?.displayName(ColorUtility.parse(" "))
        filler.itemMeta = fillerMeta
        
        val fillerButton = Button.builder().icon(filler).build()
        builder.fill(fillerButton)

        val flagsInCategory = RegionFlags.ALL_FLAGS.filter { it.categoryId == categoryId }
        val flagSlots = listOf(
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34
        )

        flagsInCategory.forEachIndexed { index, flag ->
            if (index >= flagSlots.size) return@forEachIndexed
            val slot = flagSlots[index]

            val state = when {
                dto.allowFlags.contains(flag.name) -> "ALLOW"
                dto.denyFlags.contains(flag.name) -> "DENY"
                else -> "DEFAULT"
            }

            val iconMat = when (state) {
                "ALLOW" -> Material.LIME_WOOL
                "DENY" -> Material.RED_WOOL
                else -> Material.LIGHT_GRAY_WOOL
            }

            val allowState = messageService.getRawTemplate(RegionMessages.GUI_FLAG_STATE_ALLOW)
            val denyState = messageService.getRawTemplate(RegionMessages.GUI_FLAG_STATE_DENY)
            val defaultState = messageService.getRawTemplate(RegionMessages.GUI_FLAG_STATE_DEFAULT)

            val stateText = when (state) {
                "ALLOW" -> allowState
                "DENY" -> denyState
                else -> defaultState
            }

            val nextStateText = when (state) {
                "ALLOW" -> denyState
                "DENY" -> defaultState
                else -> allowState
            }

            val flagDisplayName = messageService.getRawTemplate(RegionMessages.GUI_FLAG_DISPLAYNAME).replace("<display_name>", flag.displayName)
            val flagLoreName = messageService.getRawTemplate(RegionMessages.GUI_FLAG_LORE_NAME).replace("<name>", flag.name)
            val flagLoreState = messageService.getRawTemplate(RegionMessages.GUI_FLAG_LORE_STATE).replace("<state>", stateText)
            val flagLoreClick = messageService.getRawTemplate(RegionMessages.GUI_FLAG_LORE_CLICK).replace("<next_state>", nextStateText)

            val item = itemBuilderFactory.create(iconMat)
                .name(ColorUtility.parse(flagDisplayName))
                .lore(
                    listOf(
                        flagLoreName,
                        flagLoreState,
                        "",
                        flag.description,
                        "",
                        flagLoreClick
                    ).map { ColorUtility.parse(it) }
                )
                .build()

            val btn = Button.builder()
                .icon(item)
                .onClick { p ->
                    p.playSound(p.location, Sound.UI_BUTTON_CLICK, 1.0f, 1.2f)

                    // Calcular el siguiente estado
                    val nextState = when (state) {
                        "ALLOW" -> "deny"
                        "DENY" -> "remove"
                        else -> "allow"
                    }

                    // Aplicar el cambio
                    val updatedAllow = ArrayList(dto.allowFlags)
                    val updatedDeny = ArrayList(dto.denyFlags)

                    when (nextState) {
                        "allow" -> {
                            if (!updatedAllow.contains(flag.name)) updatedAllow.add(flag.name)
                            updatedDeny.remove(flag.name)
                        }
                        "deny" -> {
                            if (!updatedDeny.contains(flag.name)) updatedDeny.add(flag.name)
                            updatedAllow.remove(flag.name)
                        }
                        "remove" -> {
                            updatedAllow.remove(flag.name)
                            updatedDeny.remove(flag.name)
                        }
                    }

                    val updatedDto = dto.copy(allowFlags = updatedAllow, denyFlags = updatedDeny)

                    regionManager.createPlatformRegion(updatedDto).thenRun {
                        if (p.isOnline) {
                            regionTaskScheduler.runAtEntity(p, Runnable {
                                openFlagsList(p, regionId, categoryId)
                            })
                        }
                    }
                }
                .build()
            builder.button(slot, btn)
        }

        // Botón de Volver
        val backItem = itemBuilderFactory.create(Material.ARROW)
            .name(ColorUtility.parse(messageService.getRawTemplate(RegionMessages.GUI_BACK)))
            .build()
        
        val backBtn = Button.builder()
            .icon(backItem)
            .onClick { p ->
                p.playSound(p.location, Sound.ITEM_BOOK_PAGE_TURN, 1.0f, 1.0f)
                regionTaskScheduler.runAtEntity(p, Runnable {
                    openCategorySelection(p, regionId)
                })
            }
            .build()
        builder.button(40, backBtn)

        builder.build().open(player)
    }
}
