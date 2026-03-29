#include "audio_capturer.h"
#include <android/log.h>
#include <cstring>
#include <SLES/OpenSLES.h>
#include <SLES/OpenSLES_Android.h>

#define LOG_TAG "AudioCapturer"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)

// OpenSL ES engine state
struct OpenSLESState {
    SLObjectItf engine_obj = nullptr;
    SLEngineItf engine = nullptr;
    SLObjectItf recorder_obj = nullptr;
    SLRecordItf recorder = nullptr;
    SLObjectItf input_mix_obj = nullptr;
};

// Global OpenSL ES state (simplified for demo - in production use thread-local or per-instance)
static OpenSLESState g_sles_state;

AudioCapturer::AudioCapturer() {
    LOGI("AudioCapturer created");
}

AudioCapturer::~AudioCapturer() {
    stop();
    cleanup_audio_engine();
    LOGI("AudioCapturer destroyed");
}

bool AudioCapturer::initialize(const char* session_id) {
    if (initialized_.load()) {
        LOGD("Already initialized");
        return true;
    }

    if (session_id == nullptr || strlen(session_id) == 0) {
        set_error(1, "Invalid session ID");
        return false;
    }

    session_id_ = session_id;
    LOGI("Initializing for session: %s", session_id);

    if (!init_audio_engine()) {
        set_error(2, "Failed to initialize audio engine");
        return false;
    }

    initialized_.store(true);
    LOGI("AudioCapturer initialized successfully");
    return true;
}

bool AudioCapturer::init_audio_engine() {
    // Create OpenSL ES engine
    SLresult result = slCreateEngine(&g_sles_state.engine_obj, 0, nullptr, 0, nullptr, nullptr);
    if (result != SL_RESULT_SUCCESS) {
        LOGE("Failed to create OpenSL ES engine: %d", result);
        return false;
    }

    (*g_sles_state.engine_obj)->Realize(g_sles_state.engine_obj, SL_BOOLEAN_FALSE);
    result = (*g_sles_state.engine_obj)->GetInterface(g_sles_state.engine_obj, SL_IID_ENGINE, &g_sles_state.engine);
    
    if (result != SL_RESULT_SUCCESS) {
        LOGE("Failed to get engine interface: %d", result);
        return false;
    }

    // Create input mix (required for audio capture)
    const SLInterfaceID ids[1] = {SL_IID_ANDROIDSIMPLEBUFFERQUEUE};
    const SLboolean req[1] = {SL_BOOLEAN_TRUE};
    result = (*g_sles_state.engine)->CreateOutputMix(g_sles_state.engine, &g_sles_state.input_mix_obj, 0, ids, req);
    
    if (result != SL_RESULT_SUCCESS) {
        LOGE("Failed to create output mix: %d", result);
        return false;
    }

    (*g_sles_state.input_mix_obj)->Realize(g_sles_state.input_mix_obj, SL_BOOLEAN_FALSE);
    LOGI("OpenSL ES engine initialized");
    return true;
}

bool AudioCapturer::start() {
    if (running_.load()) {
        LOGD("Capture already running");
        return true;
    }

    if (!initialized_.load()) {
        set_error(3, "Not initialized");
        return false;
    }

    running_.store(true);
    capture_thread_ = std::make_unique<std::thread>([this]() { capture_worker(); });
    LOGI("Audio capture thread started");
    return true;
}

void AudioCapturer::stop() {
    if (!running_.load()) return;

    running_.store(false);
    if (capture_thread_ && capture_thread_->joinable()) {
        capture_thread_->join();
    }
    capture_thread_.reset();
    LOGI("Audio capture stopped");
}

void AudioCapturer::capture_worker() {
    LOGI("Capture worker thread started");
    
    const int samples_per_buffer = (AudioConfig::SAMPLE_RATE * AudioConfig::BUFFER_SIZE_MS) / 1000;
    
    while (running_.load()) {
        try {
            // Simulate reading from audio source
            // In production, this would read from actual downlink audio source
            // For now, generate silent frames to maintain structure
            
            PCMFrame frame;
            frame.samples.resize(samples_per_buffer);
            frame.channel_count = AudioConfig::CHANNELS;
            frame.sample_rate = AudioConfig::SAMPLE_RATE;
            
            // Fill with silence for now (will be replaced with actual audio source)
            std::fill(frame.samples.begin(), frame.samples.end(), 0);
            
            // Queue frame for retrieval
            {
                std::lock_guard<std::mutex> lock(queue_mutex_);
                if (frame_queue_.size() < MAX_QUEUE_SIZE) {
                    frame_queue_.push(frame);
                } else {
                    LOGD("Frame queue full, dropping frame");
                }
            }
            
            // Sleep for buffer duration
            std::this_thread::sleep_for(std::chrono::milliseconds(AudioConfig::BUFFER_SIZE_MS));
            
        } catch (const std::exception& e) {
            LOGE("Error in capture worker: %s", e.what());
            break;
        }
    }
    
    LOGI("Capture worker thread ending");
}

int AudioCapturer::read_frame(uint8_t* buffer, int buffer_size) {
    if (buffer == nullptr || buffer_size <= 0) {
        set_error(4, "Invalid buffer parameters");
        return -1;
    }

    if (!running_.load()) {
        set_error(5, "Not running");
        return 0;
    }

    try {
        std::lock_guard<std::mutex> lock(queue_mutex_);
        
        if (frame_queue_.empty()) {
            // No frame available yet
            return 0;
        }

        PCMFrame frame = frame_queue_.front();
        frame_queue_.pop();

        // Copy frame data to output buffer
        const size_t copy_size = std::min(
            static_cast<size_t>(buffer_size),
            frame.samples.size() * sizeof(int16_t)
        );

        std::memcpy(buffer, frame.samples.data(), copy_size);
        LOGD("Read %zu bytes from audio frame", copy_size);
        return static_cast<int>(copy_size);

    } catch (const std::exception& e) {
        LOGE("Error reading frame: %s", e.what());
        set_error(6, "Failed to read frame");
        return -1;
    }
}

void AudioCapturer::cleanup_audio_engine() {
    stop();  // Ensure capture is stopped first

    if (g_sles_state.recorder_obj != nullptr) {
        (*g_sles_state.recorder_obj)->Destroy(g_sles_state.recorder_obj);
        g_sles_state.recorder_obj = nullptr;
    }

    if (g_sles_state.input_mix_obj != nullptr) {
        (*g_sles_state.input_mix_obj)->Destroy(g_sles_state.input_mix_obj);
        g_sles_state.input_mix_obj = nullptr;
    }

    if (g_sles_state.engine_obj != nullptr) {
        (*g_sles_state.engine_obj)->Destroy(g_sles_state.engine_obj);
        g_sles_state.engine_obj = nullptr;
        g_sles_state.engine = nullptr;
    }

    LOGI("Audio engine cleanup complete");
}

void AudioCapturer::set_error(int code, const char* message) {
    last_error_ = code;
    if (message != nullptr) {
        std::strncpy(error_message_, message, sizeof(error_message_) - 1);
        error_message_[sizeof(error_message_) - 1] = '\0';
    }
    LOGE("Error %d: %s", code, message);
}
