#ifndef STORM_MULTIPLAYER_HPP
#define STORM_MULTIPLAYER_HPP

#include "storm_neogeo_core.h"
#include <cstdint>
#include <string>

namespace storm {

class StormMultiplayerManager {
public:
    StormMultiplayerManager();
    ~StormMultiplayerManager();

    int start(int mode, const char* host_ip, int port, int clock_port, const char* room_name);
    void stop();
    int get_status(StormNeogeoLinkStatus* out_status) const;
    int poll_printer_image(uint32_t* dst_rgba, int max_pixels, int* out_w, int* out_h);

    static int discover_lan(StormNeogeoLanRoom* out_rooms, int max_rooms, int timeout_ms);

private:
    int mode_ = STORM_LINK_NONE;
    int connected_ = 0;
    int port_ = 0;
    std::string room_name_;
    std::string peer_info_;
    std::string status_text_ = "Idle";
};

} // namespace storm

#endif // STORM_MULTIPLAYER_HPP
