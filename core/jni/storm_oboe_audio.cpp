#ifdef ANDROID

#include <oboe/Oboe.h>
#include <sys/system_properties.h>
#include "storm_neogeo_core.h"
#include "StormAudioStereoPanorama.hpp"
#include <algorithm>
#include <atomic>
#include <cctype>
#include <mutex>
#include <string>
#include <vector>

namespace storm {

namespace {

std::string read_sys_prop_lower(const char* name) {
    char buf[PROP_VALUE_MAX] = {};
    const int len = __system_property_get(name, buf);
    if (len <= 0) return {};
    std::string out(buf, static_cast<size_t>(len));
    for (char& ch : out) {
        ch = static_cast<char>(std::tolower(static_cast<unsigned char>(ch)));
    }
    return out;
}

bool contains_any(const std::string& haystack, const char* const* needles, size_t count) {
    for (size_t i = 0; i < count; ++i) {
        if (haystack.find(needles[i]) != std::string::npos) return true;
    }
    return false;
}

bool detect_mtk_device() {
    static const char* kMtkTokens[] = {"mt6", "mt8", "helio", "dimensity", "mediatek", "mtk"};
    const std::string hw = read_sys_prop_lower("ro.hardware");
    const std::string plat = read_sys_prop_lower("ro.board.platform");
    const std::string soc = read_sys_prop_lower("ro.soc.manufacturer");
    return contains_any(hw, kMtkTokens, 6) ||
           contains_any(plat, kMtkTokens, 6) ||
           contains_any(soc, kMtkTokens, 6);
}

bool detect_low_end_or_mali_device() {
    if (detect_mtk_device()) return true;
    static const char* kMaliTokens[] = {"mali", "exynos", "kirin", "unisoc", "sprd", "sc98", "ums"};
    const std::string hw = read_sys_prop_lower("ro.hardware");
    const std::string plat = read_sys_prop_lower("ro.board.platform");
    const std::string gpu = read_sys_prop_lower("ro.hardware.egl");
    return contains_any(hw, kMaliTokens, 7) ||
           contains_any(plat, kMaliTokens, 7) ||
           contains_any(gpu, kMaliTokens, 7);
}

} // namespace

class OboeAudioEngine : public oboe::AudioStreamDataCallback, public oboe::AudioStreamErrorCallback {
public:
    bool start(StormNeogeoContext* ctx, int sample_rate = 48000) {
        std::lock_guard<std::mutex> lock(mu_);
        stop_locked();
        ctx_.store(ctx, std::memory_order_release);
        sample_rate_ = sample_rate;
        is_mtk_ = detect_mtk_device();
        is_low_end_or_mali_ = detect_low_end_or_mali_device();
        underrun_guard_ = storm::audio::StormOboeUnderrunGuard{};
        callback_ticks_ = 0;
        return open_and_start_locked();
    }

    void stop() {
        std::lock_guard<std::mutex> lock(mu_);
        stop_locked();
    }

    void set_paused(bool paused) {
        paused_.store(paused, std::memory_order_release);
    }

    void set_latency_ms(int latency_ms) {
        const int clamped = std::clamp(latency_ms, 6, 192);
        audio_latency_ms_.store(clamped, std::memory_order_relaxed);
        std::lock_guard<std::mutex> lock(mu_);
        if (stream_) {
            const int32_t burst = stream_->getFramesPerBurst();
            const int32_t cap = stream_->getBufferCapacityInFrames();
            if (burst > 0 && cap > 0) {
                const int safe_frames = storm::audio::storm_compute_safe_oboe_buffer_frames(
                    clamped, sample_rate_, burst, is_low_end_or_mali_, 0);
                const int32_t target = std::clamp(safe_frames, std::min(burst * 2, cap), cap);
                stream_->setBufferSizeInFrames(target);
            }
        }
    }

    void apply_pending_buffer_size_non_rt() {
        if (pending_buf_frames_.load(std::memory_order_acquire) <= 0) return;
        const int32_t target = pending_buf_frames_.exchange(0, std::memory_order_acq_rel);
        if (target <= 0) return;
        std::lock_guard<std::mutex> lock(mu_);
        if (stream_ && running_.load(std::memory_order_acquire)) {
            stream_->setBufferSizeInFrames(target);
        }
    }

    std::atomic<int32_t> pending_buf_frames_{0};

    oboe::DataCallbackResult onAudioReady(oboe::AudioStream* stream, void* audioData, int32_t numFrames) override {
        auto* dst = static_cast<int16_t*>(audioData);
        StormNeogeoContext* ctx = ctx_.load(std::memory_order_acquire);
        if (!running_.load(std::memory_order_acquire) || paused_.load(std::memory_order_acquire) || !ctx) {
            emit_fade_tail_and_zero(dst, 0, numFrames);
            return oboe::DataCallbackResult::Continue;
        }
        int got = storm_neogeo_read_audio(ctx, dst, numFrames);
        if (got > 0) {
            last_out_l_ = dst[(got - 1) * 2];
            last_out_r_ = dst[(got - 1) * 2 + 1];
        }
        if (got < numFrames) {
            // Core audio ring already applies click-free fade-out on underrun; avoid double fade-out.
            std::fill_n(dst + got * 2, (numFrames - got) * 2, int16_t(0));
            last_out_l_ = 0;
            last_out_r_ = 0;
        }
        if (stream && ((++callback_ticks_ & 15u) == 0u)) {
            const auto xr = stream->getXRunCount();
            if (xr) {
                const int32_t burst = stream->getFramesPerBurst();
                const int32_t cap = stream->getBufferCapacityInFrames();
                if (burst > 0 && cap > 0) {
                    const int safe = underrun_guard_.update_and_compute_frames(
                        audio_latency_ms_.load(std::memory_order_relaxed),
                        sample_rate_,
                        burst,
                        is_low_end_or_mali_,
                        xr.value());
                    const int32_t target = std::clamp(safe, std::min(burst * 2, cap), cap);
                    if (target > stream->getBufferSizeInFrames()) {
                        pending_buf_frames_.store(target, std::memory_order_release);
                    }
                }
            }
        }
        return oboe::DataCallbackResult::Continue;
    }

    void onErrorAfterClose(oboe::AudioStream* stream, oboe::Result error) override {
        (void)stream;
        (void)error;
        std::lock_guard<std::mutex> lock(mu_);
        if (!running_.load(std::memory_order_acquire) || !ctx_.load(std::memory_order_acquire)) {
            return;
        }
        stream_.reset();
        open_and_start_locked();
    }

private:
    bool open_and_start_locked() {
        if (is_mtk_) {
            // Disable AAudio MMAP on MediaTek SoCs to prevent DMA stall / crackle
            oboe::OboeExtensions::setMMapEnabled(false);
        }
        auto configure_builder = [&](oboe::AudioStreamBuilder& b, oboe::AudioApi api, oboe::PerformanceMode perf) {
            b.setDirection(oboe::Direction::Output)
             ->setAudioApi(api)
             ->setPerformanceMode(perf)
             ->setSharingMode(oboe::SharingMode::Shared)
             ->setFormat(oboe::AudioFormat::I16)
             ->setChannelCount(oboe::ChannelCount::Stereo)
             ->setSampleRate(sample_rate_)
             ->setDataCallback(this)
             ->setErrorCallback(this);
        };

        oboe::AudioStreamBuilder builder;
        configure_builder(builder, oboe::AudioApi::Unspecified, oboe::PerformanceMode::LowLatency);
        oboe::Result res = builder.openStream(stream_);
        if (res != oboe::Result::OK || !stream_) {
            oboe::AudioStreamBuilder perf_none_builder;
            configure_builder(perf_none_builder, oboe::AudioApi::Unspecified, oboe::PerformanceMode::None);
            res = perf_none_builder.openStream(stream_);
        }
        // AAudio -> OpenSLES fallback when AAudio fails or is unstable
        if (res != oboe::Result::OK || !stream_) {
            oboe::AudioStreamBuilder opensl_builder;
            configure_builder(opensl_builder, oboe::AudioApi::OpenSLES, oboe::PerformanceMode::LowLatency);
            res = opensl_builder.openStream(stream_);
            if (res != oboe::Result::OK || !stream_) {
                oboe::AudioStreamBuilder opensl_safe_builder;
                configure_builder(opensl_safe_builder, oboe::AudioApi::OpenSLES, oboe::PerformanceMode::None);
                res = opensl_safe_builder.openStream(stream_);
                if (res != oboe::Result::OK || !stream_) return false;
            }
        }
        {
            const int32_t burst = stream_->getFramesPerBurst();
            const int32_t cap = stream_->getBufferCapacityInFrames();
            if (burst > 0 && cap > 0) {
                const int safe_frames = storm::audio::storm_compute_safe_oboe_buffer_frames(
                    audio_latency_ms_.load(std::memory_order_relaxed),
                    sample_rate_,
                    burst,
                    is_low_end_or_mali_,
                    0);
                const int32_t target = std::clamp(safe_frames, std::min(burst * 2, cap), cap);
                stream_->setBufferSizeInFrames(target);
            }
        }
        res = stream_->requestStart();
        if (res != oboe::Result::OK && stream_->getAudioApi() == oboe::AudioApi::AAudio) {
            stream_->close();
            stream_.reset();
            oboe::AudioStreamBuilder opensl_builder;
            configure_builder(opensl_builder, oboe::AudioApi::OpenSLES, oboe::PerformanceMode::None);
            res = opensl_builder.openStream(stream_);
            if (res != oboe::Result::OK || !stream_) return false;
            res = stream_->requestStart();
        }
        if (res != oboe::Result::OK) {
            stream_->close();
            stream_.reset();
            return false;
        }
        paused_.store(false, std::memory_order_release);
        running_.store(true, std::memory_order_release);
        return true;
    }

    void stop_locked() {
        running_.store(false, std::memory_order_release);
        ctx_.store(nullptr, std::memory_order_release);
        if (stream_) {
            stream_->stop();
            stream_->close();
            stream_.reset();
        }
    }

    std::mutex mu_;
    std::shared_ptr<oboe::AudioStream> stream_;
    std::atomic<StormNeogeoContext*> ctx_{nullptr};
    int sample_rate_ = 48000;
    std::atomic<bool> running_{false};
    std::atomic<bool> paused_{false};
    std::atomic<int> audio_latency_ms_{48};
    bool is_mtk_ = false;
    bool is_low_end_or_mali_ = false;
    storm::audio::StormOboeUnderrunGuard underrun_guard_{};
    uint32_t callback_ticks_ = 0;
    int16_t last_out_l_ = 0;
    int16_t last_out_r_ = 0;

    void emit_fade_tail_and_zero(int16_t* dst, int32_t offset_frames, int32_t total_frames) {
        const int32_t remain = total_frames - offset_frames;
        if (remain <= 0) return;
        int16_t* out = dst + offset_frames * 2;
        if (last_out_l_ != 0 || last_out_r_ != 0) {
            const int32_t ramp = std::min<int32_t>(remain, 128);
            for (int32_t i = 0; i < ramp; ++i) {
                const float g = static_cast<float>(ramp - 1 - i) / static_cast<float>(ramp);
                out[i * 2 + 0] = static_cast<int16_t>(last_out_l_ * g);
                out[i * 2 + 1] = static_cast<int16_t>(last_out_r_ * g);
            }
            if (remain > ramp) {
                std::fill(out + ramp * 2, out + remain * 2, int16_t(0));
            }
            last_out_l_ = 0;
            last_out_r_ = 0;
        } else {
            std::fill_n(out, remain * 2, int16_t(0));
        }
    }
};

static OboeAudioEngine g_oboe;

bool android_audio_start(StormNeogeoContext* ctx) { return g_oboe.start(ctx, 48000); }
void android_audio_stop() { g_oboe.stop(); }
void android_audio_pause(bool paused) { g_oboe.set_paused(paused); }
void android_audio_set_latency_ms(int latency_ms) { g_oboe.set_latency_ms(latency_ms); }
void android_audio_poll_pending_buffer() { g_oboe.apply_pending_buffer_size_non_rt(); }

} // namespace storm

#endif // ANDROID
