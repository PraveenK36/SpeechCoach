package com.example.speechrecognition.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Base64;

@Service
public class WhisperService {

    private static final Logger logger = LoggerFactory.getLogger(WhisperService.class);

    @Value("${whisper.service.url:http://whisper-service:5000}")
    private String whisperServiceUrl;

    public String transcribeAudio(byte[] audioData) throws Exception {
        logger.info("Transcribing audio data of size: {} bytes", audioData.length);

        // Create WAV data in memory (no file system needed)
        byte[] wavData = createWavData(audioData);

        // Send directly to Whisper service
        String transcription = sendToWhisperService(wavData);
        return transcription;
    }

    private byte[] createWavData(byte[] audioData) throws IOException {
        // Create WAV data in memory
        ByteArrayOutputStream wavStream = new ByteArrayOutputStream();

        // WAV header for 16kHz, 16-bit, mono
        int sampleRate = 16000;
        int numChannels = 1;
        int bitsPerSample = 16;
        int dataSize = audioData.length;

        // RIFF header
        wavStream.write("RIFF".getBytes());
        wavStream.write(intToBytes(36 + dataSize)); // ChunkSize
        wavStream.write("WAVE".getBytes());

        // fmt subchunk
        wavStream.write("fmt ".getBytes());
        wavStream.write(intToBytes(16)); // Subchunk1Size (16 for PCM)
        wavStream.write(shortToBytes((short) 1)); // AudioFormat (1 for PCM)
        wavStream.write(shortToBytes((short) numChannels));
        wavStream.write(intToBytes(sampleRate));
        wavStream.write(intToBytes(sampleRate * numChannels * bitsPerSample / 8)); // ByteRate
        wavStream.write(shortToBytes((short) (numChannels * bitsPerSample / 8))); // BlockAlign
        wavStream.write(shortToBytes((short) bitsPerSample));

        // data subchunk
        wavStream.write("data".getBytes());
        wavStream.write(intToBytes(dataSize));
        wavStream.write(audioData);

        return wavStream.toByteArray();
    }

    private String sendToWhisperService(byte[] wavData) throws Exception {
        URL url = new URL(whisperServiceUrl + "/transcribe");
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();

        try {
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setDoOutput(true);
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(30000);

            // Encode audio data to base64
            String base64Audio = Base64.getEncoder().encodeToString(wavData);

            // Create JSON request
            String jsonRequest = String.format("{\"audio\":\"%s\"}", base64Audio);

            // Send request
            try (OutputStream os = conn.getOutputStream()) {
                os.write(jsonRequest.getBytes());
                os.flush();
            }

            // Read response
            int responseCode = conn.getResponseCode();
            if (responseCode == HttpURLConnection.HTTP_OK) {
                try (BufferedReader br = new BufferedReader(
                        new InputStreamReader(conn.getInputStream()))) {
                    StringBuilder response = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) {
                        response.append(line);
                    }

                    // Parse JSON response (simple parsing)
                    String jsonResponse = response.toString();
                    return extractTranscription(jsonResponse);
                }
            } else {
                throw new Exception("Whisper service returned error: " + responseCode);
            }

        } finally {
            conn.disconnect();
        }
    }

    private String extractTranscription(String jsonResponse) {
        // Simple JSON parsing - extract "text" field
        int textIndex = jsonResponse.indexOf("\"text\":");
        if (textIndex == -1) {
            return jsonResponse; // Return raw response if parsing fails
        }

        int startQuote = jsonResponse.indexOf("\"", textIndex + 7);
        int endQuote = jsonResponse.indexOf("\"", startQuote + 1);

        if (startQuote != -1 && endQuote != -1) {
            return jsonResponse.substring(startQuote + 1, endQuote);
        }

        return jsonResponse;
    }

    private byte[] intToBytes(int value) {
        return new byte[] {
                (byte) (value & 0xff),
                (byte) ((value >> 8) & 0xff),
                (byte) ((value >> 16) & 0xff),
                (byte) ((value >> 24) & 0xff)
        };
    }

    private byte[] shortToBytes(short value) {
        return new byte[] {
                (byte) (value & 0xff),
                (byte) ((value >> 8) & 0xff)
        };
    }
}