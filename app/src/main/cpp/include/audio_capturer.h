#ifndef VOIP_RECORDER_AUDIO_CAPTURER_H
#define VOIP_RECORDER_AUDIO_CAPTURER_H

#include <cstdint>
#include <memory>
#include <vector>
#include <thread>
#include <mutex>
#include <atomic>
#include <queue>

// Audio capture configuration
struct AudioConfig {
    static constexpr int SAMPLE_RATE = 48000;
    static constexpr int CHANNELS = 1;  // Mono downlink
    static constexpr int BITS_PER_SAMPLE = 16;
    static constexpr int BUFFER_SIZE_MS = 20;  // 20ms buffer = 960 samples at 48kHz
};

// PCM frame structure
struct PCMFrame {
    std::vector<int16_t> samples;
    size_t channel_count;
    int sample_rate;
};

// Audio capturer - main interface
class AudioCapturer {
public:
    AudioCapturer();
    ~AudioCapturer();

    // Lifecycle
    bool initialize(const char* session_id);
    bool start();
    void stop();
    bool is_running() const { return running_.load(); }

    // Capture operation
    int read_frame(uint8_t* buffer, int buffer_size);
    
    // Status
    const char* get_backend_name() const { return "voip_recorder_native"; }
    int get_last_error() const { return last_error_; }
    const char* get_error_message() const { return error_message_; }

private:
    // State tracking
    std::atomic<bool> running_{false};
    std::atomic<bool> initialized_{false};
    std::string session_id_;

    // Error tracking
    int last_error_ = 0;
    char error_message_[256] = {0};

    // Buffer management
    std::queue<PCMFrame> frame_queue_;
    std::mutex queue_mutex_;
    static constexpr size_t MAX_QUEUE_SIZE = 10;

    // Capture thread
    std::unique_ptr<std::thread> capture_thread_;
    void capture_worker();

    // Helper functions
    bool init_audio_engine();
    void cleanup_audio_engine();
    void set_error(int code, const char* message);
};

#endif // VOIP_RECORDER_AUDIO_CAPTURER_H
