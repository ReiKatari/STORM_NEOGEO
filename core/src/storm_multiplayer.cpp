#include "storm_multiplayer.hpp"
#include <cstring>

namespace storm {

StormMultiplayerManager::StormMultiplayerManager() = default;
StormMultiplayerManager::~StormMultiplayerManager() { stop(); }

int StormMultiplayerManager::start(int mode, const char* host_ip, int port, int /*clock_port*/, const char* room_name) {
    mode_ = mode;
    port_ = port > 0 ? port : 7840;
    room_name_ = room_name ? room_name : "STORM NEOGEO";
    peer_info_ = host_ip ? host_ip : "";
    connected_ = (mode == STORM_LINK_LOCAL_LOOPBACK) ? 1 : 0;
    status_text_ = (mode == STORM_LINK_NONE) ? "Idle" : "Ready (2P Neo Geo Link)";
    return 0;
}

void StormMultiplayerManager::stop() {
    mode_ = STORM_LINK_NONE;
    connected_ = 0;
    status_text_ = "Idle";
}

int StormMultiplayerManager::get_status(StormNeogeoLinkStatus* out_status) const {
    if (!out_status) return -1;
    std::memset(out_status, 0, sizeof(*out_status));
    out_status->mode = mode_;
    out_status->connected = connected_;
    out_status->player_id = 1;
    out_status->player_count = connected_ ? 2 : 1;
    out_status->port = port_;
    std::strncpy(out_status->room_name, room_name_.c_str(), sizeof(out_status->room_name) - 1);
    std::strncpy(out_status->peer_info, peer_info_.c_str(), sizeof(out_status->peer_info) - 1);
    std::strncpy(out_status->status_text, status_text_.c_str(), sizeof(out_status->status_text) - 1);
    return 0;
}

int StormMultiplayerManager::poll_printer_image(uint32_t* /*dst_rgba*/, int /*max_pixels*/, int* out_w, int* out_h) {
    if (out_w) *out_w = 0;
    if (out_h) *out_h = 0;
    return 0;
}

int StormMultiplayerManager::discover_lan(StormNeogeoLanRoom* /*out_rooms*/, int /*max_rooms*/, int /*timeout_ms*/) {
    return 0;
}

} // namespace storm
