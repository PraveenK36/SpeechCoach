FROM python:3.10

# Install system dependencies
RUN apt-get update && apt-get install -y \
    ffmpeg \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app

# Upgrade pip to latest version
RUN pip install --no-cache-dir --upgrade pip

# Install Python dependencies (use pre-built wheels when available)
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

# Copy application
COPY app.py .

# Expose port
EXPOSE 5000

# Set environment variables
ENV MODEL_SIZE=base
ENV PYTHONUNBUFFERED=1

# Run the application
CMD ["python", "app.py"]