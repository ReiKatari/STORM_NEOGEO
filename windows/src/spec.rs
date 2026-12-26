// Generated per emulator by the STORM Rust migration generator.
// Do not put secrets or personal tokens in this file.

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
#[allow(dead_code)]
pub enum AbiKind {
    Standard,
    Saturn,
    Spectrum,
    Windos,
    StormDs,
    Libretro3ds,
}

#[derive(Debug, Clone, Copy)]
#[allow(dead_code)]
pub struct EmulatorSpec {
    pub abi_kind: AbiKind,
    pub app_name: &'static str,
    pub slug: &'static str,
    pub gh_repo: &'static str,
    pub sgw_slug: &'static str,
    pub dll_name: &'static str,
    pub companion_dlls: &'static [&'static str],
    pub symbol_prefix: &'static str,
    pub platforms: &'static [&'static str],
    pub sgw_platform_ids: &'static [u32],
    pub libretro_systems: &'static [&'static str],
    pub rom_extensions: &'static [&'static str],
    pub has_dual_screen: bool,
    pub has_touch: bool,
    pub has_lightgun: bool,
    pub has_mic: bool,
    pub has_nfc: bool,
    pub has_disc_swap: bool,
    pub has_rumble: bool,
    pub has_vmu: bool,
    pub has_keyboard: bool,
    pub has_12key: bool,
    pub has_turbo: bool,
    pub has_lid_close: bool,
    pub default_aspect: &'static str,
    pub buttons_spec_json: &'static str,
}

pub const APP_NAME: &str = "STORM NEOGEO";
pub const SLUG: &str = "NEOGEO";
pub const GH_REPO: &str = "STORM_NEOGEO";
pub const SGW_SLUG: &str = "STORM_NEOGEO";

pub const SPEC: EmulatorSpec = EmulatorSpec {
    abi_kind: AbiKind::Standard,
    app_name: "STORM NEOGEO",
    slug: "NEOGEO",
    gh_repo: "STORM_NEOGEO",
    sgw_slug: "STORM_NEOGEO",
    dll_name: "storm_neogeo_core.dll",
    companion_dlls: &["storm_neogeo_geolith.dll", "storm_neogeo_neocd.dll", "storm_neogeo_ngp.dll"],
    symbol_prefix: "storm_neogeo",
    platforms: &["Neo Geo AES", "Neo Geo MVS", "Neo Geo CD", "Neo Geo Pocket", "Neo Geo Pocket Color"],
    sgw_platform_ids: &[272, 273, 274, 275],
    libretro_systems: &["SNK_-_Neo_Geo", "SNK_-_Neo_Geo_CD", "SNK_-_Neo_Geo_Pocket", "SNK_-_Neo_Geo_Pocket_Color"],
    rom_extensions: &["neo", "cue", "chd", "m3u", "ngp", "ngc", "zip", "7z"],
    has_dual_screen: false,
    has_touch: false,
    has_lightgun: false,
    has_mic: false,
    has_nfc: false,
    has_disc_swap: true,
    has_rumble: true,
    has_vmu: false,
    has_keyboard: false,
    has_12key: false,
    has_turbo: false,
    has_lid_close: false,
    default_aspect: "4:3",
    buttons_spec_json: r#"{"short_name": "NEOGEO", "buttons": ["UP", "DOWN", "LEFT", "RIGHT", "COIN", "START", "A", "B", "C", "X"], "has_turbo": false, "has_keypad": false, "has_dual_screen": false, "has_vmu": false}"#,
};
