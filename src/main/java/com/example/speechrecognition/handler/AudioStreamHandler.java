package com.example.speechrecognition.handler;

import com.example.speechrecognition.service.WhisperService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.BinaryWebSocketHandler;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class AudioStreamHandler extends BinaryWebSocketHandler {

    private static final Logger logger = LoggerFactory.getLogger(AudioStreamHandler.class);
    private final WhisperService whisperService;
    private final Map<String, ByteArrayOutputStream> sessionBuffers = new ConcurrentHashMap<>();

    // Buffer size in bytes (1 second of audio at 16kHz, 16-bit)
    private static final int BUFFER_THRESHOLD = 16000 * 2;

    public AudioStreamHandler(WhisperService whisperService) {
        this.whisperService = whisperService;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        logger.info("WebSocket connection established: {}", session.getId());
        sessionBuffers.put(session.getId(), new ByteArrayOutputStream());
        session.sendMessage(new TextMessage("{\"status\":\"connected\",\"message\":\"Ready to receive audio\"}"));
    }

    @Override
    protected void handleBinaryMessage(WebSocketSession session, BinaryMessage message) throws Exception {
        String sessionId = session.getId();
        ByteArrayOutputStream buffer = sessionBuffers.get(sessionId);

        if (buffer == null) {
            logger.warn("No buffer found for session: {}", sessionId);
            return;
        }

        // Append audio data to buffer
        byte[] audioData = message.getPayload().array();
        buffer.write(audioData);

        logger.debug("Received {} bytes of audio data. Total buffered: {} bytes",
                audioData.length, buffer.size());

        // Process when buffer reaches threshold
        if (buffer.size() >= BUFFER_THRESHOLD) {
            processAudioBuffer(session, buffer);
        }
    }

    @Override
    public void handleTextMessage(WebSocketSession session, TextMessage message) {
        String payload = message.getPayload();
        logger.info("Received text message: {}", payload);

        // Handle control messages
        if ("PROCESS_NOW".equals(payload)) {
            ByteArrayOutputStream buffer = sessionBuffers.get(session.getId());
            if (buffer != null && buffer.size() > 0) {
                processAudioBuffer(session, buffer);
            }
        } else if ("RESET".equals(payload)) {
            ByteArrayOutputStream buffer = sessionBuffers.get(session.getId());
            if (buffer != null) {
                buffer.reset();
                try {
                    session.sendMessage(new TextMessage("{\"status\":\"reset\",\"message\":\"Buffer cleared\"}"));
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            }
        }
    }

    private void processAudioBuffer(WebSocketSession session, ByteArrayOutputStream buffer) {
        try {
            logger.info("Processing audio buffer of size: {} bytes", buffer.size());

            // Send processing status
            session.sendMessage(new TextMessage("{\"status\":\"processing\",\"message\":\"Transcribing audio...\"}"));

            // Get audio bytes
            byte[] audioBytes = buffer.toByteArray();

            // Call Whisper service
            String transcription = whisperService.transcribeAudio(audioBytes);

            // Send transcription result
            String result = String.format("{\"status\":\"transcription\",\"text\":\"%s\"}",
                    escapeJson(transcription));
            session.sendMessage(new TextMessage(result));

            logger.info("Transcription: {}", transcription);

            // Clear buffer
            buffer.reset();

        } catch (Exception e) {
            logger.error("Error processing audio buffer", e);
            try {
                String error = String.format("{\"status\":\"error\",\"message\":\"%s\"}",
                        escapeJson(e.getMessage()));
                session.sendMessage(new TextMessage(error));
            } catch (IOException ioException) {
                logger.error("Error sending error message", ioException);
            }
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
        logger.info("WebSocket connection closed: {} - Status: {}", session.getId(), status);
        sessionBuffers.remove(session.getId());
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) throws Exception {
        logger.error("WebSocket transport error for session: {}", session.getId(), exception);
        sessionBuffers.remove(session.getId());
    }

    private String escapeJson(String text) {
        if (text == null) return "";
        return text.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }
}