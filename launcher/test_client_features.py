import re
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
AURA = ROOT / "src" / "main" / "java" / "dev" / "aura"


def source(name):
    return (AURA / name).read_text(encoding="utf-8")


class AuraClientStructureTests(unittest.TestCase):
    """Source-level smoke tests. Runtime visuals still require launching Minecraft."""

    @classmethod
    def setUpClass(cls):
        cls.screen = source("AuraScreen.java")
        cls.client = source("AuraClient.java")
        cls.config = source("Config.java")
        cls.hud = source("Hud.java")
        cls.cosmetics_screen = source("CosmeticsScreen.java")
        cls.cosmetics_feature = source("CosmeticsFeature.java")
        cls.keybind_screen = source("AuraKeybindScreen.java")
        cls.keyviz = source("KeyViz.java")
        cls.hit_sound = source("HitSound.java")

    def test_all_main_menu_categories_are_present(self):
        match = re.search(r'TABS\s*=\s*\{([^}]+)\}', self.screen)
        self.assertIsNotNone(match, "Aura menu tabs declaration is missing")
        tabs = re.findall(r'"([^"]+)"', match.group(1))
        self.assertEqual(
            tabs,
            ["Combat", "Cosmetics", "World", "Visuals", "HUD",
             "Sounds", "Movement", "Player", "Accounts", "Settings"],
        )

    def test_ui_and_keypress_sounds_are_wired(self):
        for marker in (
            "Звуки интерфейса Aura",
            "Звуки клавиш и мыши",
            "Громкость звуков клавиш",
            "c.uiSounds",
            "c.keySounds",
            "c.keySoundVolume",
        ):
            self.assertIn(marker, self.screen)
        self.assertIn("KeyViz.tick(client)", self.client)
        self.assertIn("GLFW.glfwGetKey", self.keyviz)
        self.assertIn("GLFW.glfwGetMouseButton", self.keyviz)
        self.assertIn("client.player.playSound", self.keyviz)

    def test_hit_sound_is_exposed_and_registered(self):
        self.assertIn('"Звук удара"', self.screen)
        self.assertIn("HitSound.register()", self.client)
        self.assertIn("AttackEntityCallback.EVENT.register", self.hit_sound)

    def test_keybinding_editor_opens_minecraft_controls(self):
        self.assertIn("KeyBindingHelper.registerKeyBinding", self.client)
        self.assertIn("new AuraKeybindScreen", self.screen)
        self.assertIn("new ControlsOptionsScreen", self.keybind_screen)

    def test_hud_rendering_and_editor_are_registered(self):
        self.assertIn("HudElementRegistry.addLast", self.client)
        self.assertIn("Hud.render(context)", self.client)
        self.assertIn("new HudEditScreen", self.screen)
        self.assertIn("ELEMENTS =", self.hud)

    def test_minimap_includes_player_and_mob_portraits(self):
        for marker in (
            "config.minimapEntities",
            "config.minimapPlayers",
            "config.minimapHostile",
            "config.minimapPassive",
            "drawMinimapMob",
            "getEntityRenderDispatcher",
        ):
            self.assertIn(marker, self.hud)

    def test_cosmetic_options_are_connected_to_player_renderer(self):
        for marker in (
            "AuraScreen.HATS",
            "AuraScreen.WINGS",
            "AuraScreen.CAPES",
            "AuraScreen.BACKS",
            "AuraScreen.TAILS",
            "Pets.NAMES",
        ):
            self.assertIn(marker, self.cosmetics_screen)
        self.assertIn("new CosmeticsFeature", self.client)
        for marker in ("config.hat", "config.wings", "config.cape", "config.back", "config.tail"):
            self.assertIn(marker, self.cosmetics_feature)

    def test_settings_load_save_and_backup_recovery_exist(self):
        self.assertIn("Config.load()", self.client)
        self.assertIn("public void save()", self.config)
        self.assertIn("BACKUP_FILE", self.config)
        self.assertIn("readConfig(BACKUP_FILE)", self.config)


    def test_integrated_visual_modules_are_wired_into_aura(self):
        inventory = source("InventoryTools.java")
        addons = source("Addons.java")
        hand_animation = source("mixin/HeldItemMixin.java")
        chat_animation = source("mixin/ChatHudMixin.java")
        for marker in ("dynamicCrosshair", "smoothScrolling", "smoothSwapping", "smoothHud"):
            self.assertIn(marker, self.config)
        self.assertIn("InventoryTools.sort(client)", source("AuraInventoryScreen.java"))
        self.assertIn("InventoryTools.tick(client)", self.client)
        self.assertIn("Dynamic Crosshair", self.screen)
        self.assertIn("Smooth Scrolling", self.screen)
        self.assertIn("Smooth HUD", self.screen)
        self.assertIn("Smooth Swapping", self.screen)
        self.assertIn("Chat Animation [Smooth Chat]", self.screen)
        self.assertIn("ItemTooltipCallback.EVENT.register", addons)
        self.assertIn("aura$smoothSwap", hand_animation)
        self.assertIn("aura$animateChat", chat_animation)
        self.assertIn("dynamicCrosshairSpread", self.hud)
        self.assertIn("SlotActionType.PICKUP", inventory)

    def test_1214_builtin_feature_ports_are_present(self):
        legacy = ROOT / "versions" / "1.21.4" / "java" / "dev" / "aura"
        self.assertIn("InventoryTools.sort(client)", (legacy / "AuraInventoryScreen.java").read_text(encoding="utf-8"))
        self.assertIn("InventoryTools.tick(client)", (legacy / "AuraClient.java").read_text(encoding="utf-8"))
        self.assertIn("Dynamic Crosshair", (legacy / "AuraScreen.java").read_text(encoding="utf-8"))
        self.assertIn("ChatHudMixin", (ROOT / "versions" / "1.21.4" / "resources" / "aura.1.21.4.mixins.json").read_text(encoding="utf-8"))
        self.assertIn("ItemTooltipCallback.EVENT.register", (legacy / "Addons.java").read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main()
