#!/bin/bash

# Java Speech Recognition POC - Startup Script

set -e

echo "=========================================="
echo "  Java Speech Recognition POC"
echo "  Faster-Whisper Live Transcription"
echo "=========================================="
echo ""

# Colors
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
NC='\033[0m' # No Color

# Check if we're in the right directory
if [ ! -f "docker-compose.yml" ]; then
    echo -e "${RED}Error: docker-compose.yml not found!${NC}"
    echo "Please run this script from the java-speech-poc directory"
    exit 1
fi

# Check Docker
if ! command -v docker &> /dev/null; then
    echo -e "${RED}Error: Docker is not installed${NC}"
    exit 1
fi

if ! command -v docker-compose &> /dev/null; then
    echo -e "${RED}Error: Docker Compose is not installed${NC}"
    exit 1
fi

# Check if services are already running
if docker-compose ps 2>/dev/null | grep -q "Up"; then
    echo -e "${YELLOW}Services are already running.${NC}"
    echo "What would you like to do?"
    echo "  1) Restart services"
    echo "  2) Rebuild and restart"
    echo "  3) Use existing services"
    echo "  4) Stop and exit"
    read -p "Enter choice [1-4]: " choice

    case $choice in
        1)
            echo -e "${YELLOW}Restarting services...${NC}"
            docker-compose restart
            ;;
        2)
            echo -e "${YELLOW}Rebuilding and restarting services...${NC}"
            docker-compose down
            docker-compose build --no-cache
            docker-compose up -d
            ;;
        3)
            echo -e "${GREEN}Using existing services.${NC}"
            ;;
        4)
            echo -e "${YELLOW}Stopping services...${NC}"
            docker-compose down
            exit 0
            ;;
        *)
            echo -e "${RED}Invalid choice${NC}"
            exit 1
            ;;
    esac
else
    # No services running, check if images exist
    if docker images | grep -q "java-speech-poc"; then
        echo -e "${YELLOW}Docker images found.${NC}"
        echo "Do you want to rebuild? (y/n)"
        read -r response
        if [[ "$response" =~ ^[Yy]$ ]]; then
            echo -e "${GREEN}Rebuilding services...${NC}"
            docker-compose build --no-cache
        fi
    else
        echo -e "${GREEN}Building services for the first time...${NC}"
        echo "This may take a few minutes (downloading dependencies and model)..."
        echo ""
        docker-compose build --no-cache
    fi

    # Start services
    echo -e "${GREEN}Starting services...${NC}"
    docker-compose up -d
fi

# Wait for services to be healthy
echo ""
echo -e "${YELLOW}Waiting for services to be ready...${NC}"

# Wait for Whisper service
echo -n "Whisper service: "
for i in {1..60}; do
    if curl -s http://localhost:5001/health > /dev/null 2>&1; then
        echo -e "${GREEN}✓ Ready${NC}"
        break
    fi
    sleep 2
    echo -n "."
    if [ $i -eq 60 ]; then
        echo -e "${RED}✗ Failed to start${NC}"
        echo "Check logs with: docker-compose logs whisper-service"
        exit 1
    fi
done

# Wait for Java app
echo -n "Java application: "
for i in {1..30}; do
    if curl -s http://localhost:8080 > /dev/null 2>&1; then
        echo -e "${GREEN}✓ Ready${NC}"
        break
    fi
    sleep 2
    echo -n "."
    if [ $i -eq 30 ]; then
        echo -e "${RED}✗ Failed to start${NC}"
        echo "Check logs with: docker-compose logs java-app"
        exit 1
    fi
done

echo ""
echo -e "${GREEN}=========================================="
echo "  Services Started Successfully!"
echo "==========================================${NC}"
echo ""
echo "📱 Web Interface:  http://localhost:8080"
echo "🔧 Whisper API:    http://localhost:5001"
echo ""
echo "Commands:"
echo "  View logs:       docker-compose logs -f"
echo "  Stop services:   docker-compose down"
echo "  Restart:         docker-compose restart"
echo ""
echo -e "${YELLOW}Opening browser...${NC}"

# Open browser (cross-platform)
if command -v xdg-open &> /dev/null; then
    xdg-open http://localhost:8080 2>/dev/null &
elif command -v open &> /dev/null; then
    open http://localhost:8080 2>/dev/null &
elif command -v start &> /dev/null; then
    start http://localhost:8080 2>/dev/null &
else
    echo "Please open http://localhost:8080 in your browser"
fi

echo ""
echo "Press Ctrl+C to view logs, or close this terminal"
echo ""

# Follow logs
docker-compose logs -f