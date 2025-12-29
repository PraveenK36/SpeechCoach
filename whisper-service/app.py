#!/usr/bin/env python3
"""
Faster-Whisper Transcription Service
Flask API for Java backend integration
"""

from flask import Flask, request, jsonify
from faster_whisper import WhisperModel
import base64
import io
import os
import logging

app = Flask(__name__)
logging.basicConfig(level=logging.INFO)
logger = logging.getLogger(__name__)

# Initialize model at startup
MODEL_SIZE = os.environ.get("MODEL_SIZE", "base")
logger.info(f"Loading Faster-Whisper model: {MODEL_SIZE}")
model = WhisperModel(MODEL_SIZE, device="cpu", compute_type="int8")
logger.info("Model loaded successfully")

@app.route('/health', methods=['GET'])
def health():
    """Health check endpoint"""
    return jsonify({"status": "healthy", "model": MODEL_SIZE})

@app.route('/transcribe', methods=['POST'])
def transcribe():
    """
    Transcribe audio endpoint
    Expects JSON: {"audio": "base64_encoded_audio"}
    Returns: {"text": "transcription", "language": "en", "duration": 1.23}
    """
    try:
        data = request.get_json()

        if not data or 'audio' not in data:
            return jsonify({"error": "No audio data provided"}), 400

        # Decode base64 audio
        audio_base64 = data['audio']
        audio_bytes = base64.b64decode(audio_base64)

        logger.info(f"Received audio data: {len(audio_bytes)} bytes")

        # Create BytesIO object (in-memory stream)
        audio_stream = io.BytesIO(audio_bytes)

        # Transcribe directly from memory - DISABLE VAD to avoid filtering all audio
        logger.info("Starting transcription...")
        segments, info = model.transcribe(
            audio_stream,
            beam_size=5,
            vad_filter=False,  # Disabled - was filtering everything
            language="en"       # Force English for better results
        )

        # Collect all segments
        full_text = []
        segment_count = 0
        for segment in segments:
            full_text.append(segment.text.strip())
            segment_count += 1

        transcription = " ".join(full_text)

        if not transcription or transcription.strip() == "":
            logger.warning("No transcription generated - audio may be empty or invalid format")
            return jsonify({
                "text": "",
                "language": info.language,
                "language_probability": float(info.language_probability),
                "duration": float(info.duration),
                "warning": "No speech detected in audio"
            })

        logger.info(f"Transcription complete ({segment_count} segments): {transcription[:100]}...")

        return jsonify({
            "text": transcription,
            "language": info.language,
            "language_probability": float(info.language_probability),
            "duration": float(info.duration)
        })

    except Exception as e:
        logger.error(f"Transcription error: {str(e)}", exc_info=True)
        return jsonify({"error": str(e)}), 500

@app.route('/', methods=['GET'])
def index():
    return jsonify({
        "service": "Faster-Whisper Transcription Service",
        "model": MODEL_SIZE,
        "endpoints": {
            "/health": "GET - Health check",
            "/transcribe": "POST - Transcribe audio (expects JSON with base64 audio)"
        }
    })

if __name__ == '__main__':
    app.run(host='0.0.0.0', port=5000, debug=False)