package com.github.berserkr2k.coreplugin.infrastructure.leaderboard

import com.github.berserkr2k.coreplugin.api.config.ItemConfig
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuConfig
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuItemConfig
import org.spongepowered.configurate.objectmapping.ConfigSerializable

@ConfigSerializable
data class ArmorStandEditorGuiConfig(
    val main: MenuConfig = MenuConfig(),
    val pose: MenuConfig = MenuConfig(),
    val rotation: MenuConfig = MenuConfig(),
    val position: MenuConfig = MenuConfig(),
    val properties: MenuConfig = MenuConfig(),
    val equipment: MenuConfig = MenuConfig()
)

private fun menuBtn(slot: Int, material: String, name: String, lore: List<String>, action: String? = null) =
    MenuItemConfig(slots = listOf(slot), item = ItemConfig(material = material, displayName = name, lore = lore), action = action)

internal fun createDefaultArmorStandEditorGuiConfig(): ArmorStandEditorGuiConfig = ArmorStandEditorGuiConfig(
    main = defaultMainMenu(),
    pose = defaultPoseMenu(),
    rotation = defaultRotationMenu(),
    position = defaultPositionMenu(),
    properties = defaultPropertiesMenu(),
    equipment = defaultEquipmentMenu()
)

private fun defaultMainMenu() = MenuConfig(
    title = "<gold><bold>Editor: ArmorStand</bold></gold>",
    size = 27,
    items = mapOf(
        "pose" to menuBtn(10, "ARMOR_STAND", "<yellow>Ajustar Pose</yellow>", listOf("<gray>Click para rotar extremidades en X/Y/Z</gray>"), "pose"),
        "position" to menuBtn(11, "FEATHER", "<yellow>Ajustar Posición y Dirección</yellow>", listOf("<gray>Click para trasladar y rotar Yaw</gray>"), "position"),
        "properties" to menuBtn(12, "COMPASS", "<yellow>Modificar Propiedades</yellow>", listOf("<gray>Brazos, Invisibilidad, Tamaño, Gravedad, Invencibilidad</gray>"), "properties"),
        "equipment" to menuBtn(13, "CHEST", "<yellow>Inventario de Equipamiento</yellow>", listOf("<gray>Click para colocar cualquier objeto en cabeza o manos</gray>"), "equipment"),
        "copy" to menuBtn(14, "PAPER", "<green>Copiar Ajustes</green>", listOf("<gray>Copia poses y propiedades físicas</gray>"), "copy"),
        "paste" to menuBtn(15, "GLOWSTONE_DUST", "<green>Pegar Ajustes</green>", listOf("<gray>Click para aplicar propiedades copiadas</gray>"), "paste"),
        "rename" to menuBtn(16, "NAME_TAG", "<yellow>Cambiar Nombre</yellow>", listOf("<gray>Haz click y escribe en el chat para asignarle nombre</gray>"), "rename"),
        "scale" to menuBtn(26, "LEVER", "<aqua>Escala de Ajuste</aqua>", listOf("<gray>Click para alternar precisión</gray>", "%scale_status%"), "scale")
    )
)

private fun defaultPoseMenu() = MenuConfig(
    title = "<gold>Editor: Ajustar Pose</gold>",
    size = 27,
    items = mapOf(
        "head" to menuBtn(10, "PLAYER_HEAD", "<yellow>Cabeza</yellow>", listOf("<gray>Rotar cabeza</gray>"), "pose_head"),
        "body" to menuBtn(11, "CHAINMAIL_CHESTPLATE", "<yellow>Cuerpo</yellow>", listOf("<gray>Rotar torso</gray>"), "pose_body"),
        "left_arm" to menuBtn(12, "STICK", "<yellow>Brazo Izquierdo</yellow>", listOf("<gray>Rotar brazo izquierdo</gray>"), "pose_left_arm"),
        "right_arm" to menuBtn(13, "STICK", "<yellow>Brazo Derecho</yellow>", listOf("<gray>Rotar brazo derecho</gray>"), "pose_right_arm"),
        "left_leg" to menuBtn(14, "LEATHER_BOOTS", "<yellow>Pierna Izquierda</yellow>", listOf("<gray>Rotar pierna izquierda</gray>"), "pose_left_leg"),
        "right_leg" to menuBtn(15, "LEATHER_BOOTS", "<yellow>Pierna Derecha</yellow>", listOf("<gray>Rotar pierna derecha</gray>"), "pose_right_leg"),
        "back" to menuBtn(26, "BARRIER", "<red>Volver al Menú Principal</red>", listOf("<gray>Regresa al menú anterior</gray>"), "back_to_main")
    )
)

private fun defaultRotationMenu() = MenuConfig(
    title = "<gold>Rotar: %part_name%</gold>",
    size = 27,
    items = mapOf(
        "adjust_x" to menuBtn(11, "RED_WOOL", "<red>Ajustar X</red>", listOf("<gray>Click para recibir la herramienta</gray>", "<gray>y ajustar rotación en el eje X.</gray>"), "adjust_x"),
        "adjust_y" to menuBtn(13, "GREEN_WOOL", "<green>Ajustar Y</green>", listOf("<gray>Click para recibir la herramienta</gray>", "<gray>y ajustar rotación en el eje Y.</gray>"), "adjust_y"),
        "adjust_z" to menuBtn(15, "BLUE_WOOL", "<blue>Ajustar Z</blue>", listOf("<gray>Click para recibir la herramienta</gray>", "<gray>y ajustar rotación en el eje Z.</gray>"), "adjust_z"),
        "back" to menuBtn(26, "BARRIER", "<red>Volver a Selección de Partes</red>", listOf("<gray>Regresa al menú de poses</gray>"), "back_to_pose")
    )
)

private fun defaultPositionMenu() = MenuConfig(
    title = "<gold>Física: Posición y Rotación</gold>",
    size = 27,
    items = mapOf(
        "move_x_plus" to menuBtn(10, "COAL", "<yellow>Mover X + (Este)</yellow>", listOf("<gray>Mueve %dist% bloques al Este</gray>"), "move_x_plus"),
        "move_x_minus" to menuBtn(11, "COAL_ORE", "<yellow>Mover X - (Oeste)</yellow>", listOf("<gray>Mueve %dist% bloques al Oeste</gray>"), "move_x_minus"),
        "move_y_plus" to menuBtn(12, "IRON_INGOT", "<yellow>Mover Y + (Arriba)</yellow>", listOf("<gray>Mueve %dist% bloques hacia arriba</gray>"), "move_y_plus"),
        "move_y_minus" to menuBtn(13, "IRON_ORE", "<yellow>Mover Y - (Abajo)</yellow>", listOf("<gray>Mueve %dist% bloques hacia abajo</gray>"), "move_y_minus"),
        "move_z_plus" to menuBtn(14, "GOLD_INGOT", "<yellow>Mover Z + (Sur)</yellow>", listOf("<gray>Mueve %dist% bloques al Sur</gray>"), "move_z_plus"),
        "move_z_minus" to menuBtn(15, "GOLD_ORE", "<yellow>Mover Z - (Norte)</yellow>", listOf("<gray>Mueve %dist% bloques al Norte</gray>"), "move_z_minus"),
        "yaw_plus" to menuBtn(16, "OAK_LOG", "<gold>Rotar Dirección + (Derecha)</gold>", listOf("<gray>Rota %deg% grados a la derecha</gray>"), "yaw_plus"),
        "yaw_minus" to menuBtn(17, "STRIPPED_OAK_LOG", "<gold>Rotar Dirección - (Izquierda)</gold>", listOf("<gray>Rota %deg% grados a la izquierda</gray>"), "yaw_minus"),
        "back" to menuBtn(26, "BARRIER", "<red>Volver al Menú Principal</red>", listOf("<gray>Regresa al menú anterior</gray>"), "back_to_main")
    )
)

private fun defaultPropertiesMenu() = MenuConfig(
    title = "<gold>Modificar Propiedades Físicas</gold>",
    size = 27,
    items = mapOf(
        "toggle_arms" to menuBtn(10, "ARMOR_STAND", "<yellow>Alternar Brazos</yellow>", listOf("<gray>Brazos activos: %arms_status%</gray>"), "toggle_arms"),
        "toggle_visibility" to menuBtn(11, "GLASS", "<yellow>Alternar Invisibilidad</yellow>", listOf("<gray>Visibilidad activa: %visibility_status%</gray>"), "toggle_visibility"),
        "toggle_baseplate" to menuBtn(12, "STONE_SLAB", "<yellow>Alternar Baseplate</yellow>", listOf("<gray>Plato base activo: %baseplate_status%</gray>"), "toggle_baseplate"),
        "toggle_small" to menuBtn(13, "RABBIT_FOOT", "<yellow>Alternar Tamaño</yellow>", listOf("<gray>Tamaño pequeño: %small_status%</gray>"), "toggle_small"),
        "toggle_gravity" to menuBtn(14, "ANVIL", "<yellow>Alternar Gravedad</yellow>", listOf("<gray>Gravedad activa: %gravity_status%</gray>"), "toggle_gravity"),
        "toggle_invulnerable" to menuBtn(15, "NETHERITE_INGOT", "<yellow>Alternar Invulnerabilidad</yellow>", listOf("<gray>Invencible: %invulnerable_status%</gray>"), "toggle_invulnerable"),
        "back" to menuBtn(26, "BARRIER", "<red>Volver al Menú Principal</red>", listOf("<gray>Regresa al menú anterior</gray>"), "back_to_main")
    )
)

private fun defaultEquipmentMenu() = MenuConfig(
    title = "<gold>Equipamiento Avanzado</gold>",
    size = 27,
    items = mapOf(
        "label_head" to menuBtn(1, "PLAYER_HEAD", "<aqua>Ranura: Cabeza (Cascos, Calabazas, Banners)</aqua>", listOf("<gray>Coloca ítems abajo en el slot #10</gray>")),
        "label_chest" to menuBtn(2, "NETHERITE_CHESTPLATE", "<aqua>Ranura: Pecho (Pecheras)</aqua>", listOf("<gray>Coloca ítems abajo en el slot #11</gray>")),
        "label_legs" to menuBtn(3, "NETHERITE_LEGGINGS", "<aqua>Ranura: Piernas (Pantalones)</aqua>", listOf("<gray>Coloca ítems abajo en el slot #12</gray>")),
        "label_feet" to menuBtn(4, "NETHERITE_BOOTS", "<aqua>Ranura: Pies (Botas)</aqua>", listOf("<gray>Coloca ítems abajo en el slot #13</gray>")),
        "label_mainhand" to menuBtn(5, "DIAMOND_SWORD", "<aqua>Ranura: Mano Principal (Espadas, Herramientas, Bloques)</aqua>", listOf("<gray>Coloca ítems abajo en el slot #14</gray>")),
        "label_offhand" to menuBtn(6, "SHIELD", "<aqua>Ranura: Mano Secundaria (Escudos, Dual Wielding)</aqua>", listOf("<gray>Coloca ítems abajo en el slot #15</gray>"))
    )
)
