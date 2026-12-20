package com.github.berserkr2k.coreplugin.architecture

import com.tngtech.archunit.base.DescribedPredicate
import com.tngtech.archunit.core.domain.JavaMethodCall
import com.tngtech.archunit.junit.AnalyzeClasses
import com.tngtech.archunit.junit.ArchTest
import com.tngtech.archunit.lang.ArchRule
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses

@AnalyzeClasses(packages = ["com.github.berserkr2k.coreplugin"])
class PlatformGuardrailsTest {

    @ArchTest
    val no_spigot_or_legacy_vault_dependencies: ArchRule = noClasses()
        .that().resideInAPackage("com.github.berserkr2k.coreplugin..")
        .should().dependOnClassesThat().resideInAnyPackage(
            "org.spigotmc..",
            "net.md_5..",
            "net.milkbowl.vault.economy.."
        )
        .`as`("CorePlugin is strictly Paper-native and VaultUnlocked-only (no Spigot, Bungee chat, or legacy Vault 1).")

    @ArchTest
    val no_legacy_cloud_command_manager: ArchRule = noClasses()
        .that().resideInAPackage("com.github.berserkr2k.coreplugin..")
        .should().dependOnClassesThat().haveFullyQualifiedName("org.incendo.cloud.paper.LegacyPaperCommandManager")
        .`as`("Use Cloud v2 native PaperCommandManager instead of LegacyPaperCommandManager.")

    @ArchTest
    val no_legacy_bukkit_scheduler: ArchRule = noClasses()
        .that().resideInAPackage("com.github.berserkr2k.coreplugin..")
        .should().dependOnClassesThat().haveFullyQualifiedName("org.bukkit.scheduler.BukkitRunnable")
        .orShould().callMethodWhere(object : DescribedPredicate<JavaMethodCall>("calls Bukkit.getScheduler()") {
            override fun test(call: JavaMethodCall): Boolean =
                call.name == "getScheduler" && call.target.owner.fullName == "org.bukkit.Bukkit"
        })
        .`as`("Use TaskScheduler or RegionTaskScheduler for Folia/Paper-safe scheduling.")

    @ArchTest
    val nms_must_be_isolated_to_hologram_packets: ArchRule = noClasses()
        .that().resideInAPackage("com.github.berserkr2k.coreplugin..")
        .and().resideOutsideOfPackage("..infrastructure.hologram.packet..")
        .should().dependOnClassesThat().resideInAnyPackage(
            "net.minecraft..",
            "org.bukkit.craftbukkit.."
        )
        .`as`("NMS and CraftBukkit imports are permitted only inside the isolated hologram packet adapter.")

    @ArchTest
    val core_api_must_remain_clean: ArchRule = noClasses()
        .that().resideInAPackage("com.github.berserkr2k.coreplugin.api..")
        .should().dependOnClassesThat().resideInAnyPackage(
            "com.github.berserkr2k.coreplugin.infrastructure..",
            "com.github.berserkr2k.coreplugin.platform..",
            "org.incendo.cloud.paper..",
            "com.zaxxer.hikari.."
        )
        .`as`("core-api must contain pure public contracts without leaking implementations, cloud-paper, or HikariCP.")

    @ArchTest
    val core_platform_must_not_depend_on_infrastructure: ArchRule = noClasses()
        .that().resideInAPackage("com.github.berserkr2k.coreplugin.platform..")
        .should().dependOnClassesThat().resideInAPackage("com.github.berserkr2k.coreplugin.infrastructure..")
        .`as`("core-platform must contain only Paper platform adapters with zero gameplay/infrastructure dependencies.")
}
