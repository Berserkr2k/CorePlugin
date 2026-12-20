package com.github.berserkr2k.coreplugin.infrastructure.mechanics.combat

import org.spongepowered.configurate.objectmapping.ConfigSerializable
import org.spongepowered.configurate.objectmapping.meta.Setting

@ConfigSerializable
class DeathMessageConfig {
    @Setting("messages")
    val messages: Map<String, List<String>> = mapOf(
        "player-kill" to listOf(
            "<red><victim></red> fue cazado hasta la muerte por <gold><killer></gold>",
            "<gold><killer></gold> acabó con la vida de <red><victim></red>",
            "<red><victim></red> no pudo escapar de <gold><killer></gold>"
        ),
        "player-assisted-fall" to listOf(
            "<red><victim></red> intentó escapar de <gold><killer></gold> pero cayó al vacío",
            "<red><victim></red> fue empujado al abismo por <gold><killer></gold>"
        ),
        "player-assisted-void" to listOf(
            "<red><victim></red> fue arrojado al vacío por <gold><killer></gold>",
            "<red><victim></red> intentó huir de <gold><killer></gold> directo al fin del mundo"
        ),
        "player-assisted-fire" to listOf(
            "<red><victim></red> fue calcinado por <gold><killer></gold>",
            "<red><victim></red> se quemó vivo intentando escapar de <gold><killer></gold>"
        ),
        "player-assisted-environment" to listOf(
            "<red><victim></red> murió por <cause> intentando huir de <gold><killer></gold>"
        ),
        "mob-kill" to listOf(
            "<red><victim></red> fue asesinado por <yellow><killer></yellow>",
            "<red><victim></red> no sobrevivió al ataque de <yellow><killer></yellow>"
        ),
        "fall" to listOf(
            "<red><victim></red> descubrió la gravedad",
            "<red><victim></red> aterrizó de forma incorrecta"
        ),
        "fire" to listOf(
            "<red><victim></red> terminó convertido en carbón",
            "<red><victim></red> se bañó en lava"
        ),
        "void" to listOf(
            "<red><victim></red> desapareció en el vacío",
            "<red><victim></red> fue consumido por la nada"
        ),
        "environment" to listOf(
            "<red><victim></red> murió debido a <cause>"
        ),
        "other" to listOf(
            "<red><victim></red> falleció de forma misteriosa",
            "<red><victim></red> abandonó este mundo"
        )
    )
}
