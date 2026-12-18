#!/usr/bin/env bash
# Installs the CloudStream desktop app image and a .desktop launcher for the current user.
# Usage: scripts/install-desktop.sh [--skip-build] [--uninstall]
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
APP_DIR="${CLOUDSTREAM_INSTALL_DIR:-$HOME/.local/opt/cloudstream}"
DATA_HOME="${XDG_DATA_HOME:-$HOME/.local/share}"
DESKTOP_DIR="$DATA_HOME/applications"
ICON_DIR="$DATA_HOME/icons/hicolor/192x192/apps"
BIN_DIR="$HOME/.local/bin"
BIN_LINK="$BIN_DIR/cloudstream"
DESKTOP_FILE="$DESKTOP_DIR/cloudstream.desktop"

SKIP_BUILD=0
UNINSTALL=0

usage() {
    echo "Usage: $0 [--skip-build] [--uninstall]"
    echo "  --skip-build   reuse the existing createDistributable output"
    echo "  --uninstall    remove the app image, desktop entry, icon and CLI symlink"
    echo "Env: CLOUDSTREAM_INSTALL_DIR overrides the install directory (default: ~/.local/opt/cloudstream)"
}

for arg in "$@"; do
    case "$arg" in
        --skip-build) SKIP_BUILD=1 ;;
        --uninstall) UNINSTALL=1 ;;
        -h|--help) usage; exit 0 ;;
        *) echo "Unknown option: $arg" >&2; usage >&2; exit 2 ;;
    esac
done

refresh_caches() {
    if command -v update-desktop-database >/dev/null 2>&1; then
        update-desktop-database "$DESKTOP_DIR" >/dev/null 2>&1 || true
    fi
    if command -v kbuildsycoca6 >/dev/null 2>&1; then
        kbuildsycoca6 >/dev/null 2>&1 || true
    elif command -v kbuildsycoca5 >/dev/null 2>&1; then
        kbuildsycoca5 >/dev/null 2>&1 || true
    fi
}

if [ "$UNINSTALL" = 1 ]; then
    rm -rf "$APP_DIR"
    rm -f "$DESKTOP_FILE" "$ICON_DIR/cloudstream.png"
    if [ -L "$BIN_LINK" ]; then
        rm -f "$BIN_LINK"
    fi
    refresh_caches
    echo "CloudStream desktop integration removed."
    exit 0
fi

if [ "$SKIP_BUILD" = 0 ]; then
    echo "Building CloudStream desktop app image..."
    (cd "$ROOT" && ./gradlew :desktopApp:createDistributable --console=plain >/dev/null)
fi

APP_IMAGE="$ROOT/desktopApp/build/compose/binaries/main/app/CloudStream"
if [ ! -x "$APP_IMAGE/bin/CloudStream" ]; then
    echo "App image not found at $APP_IMAGE (run without --skip-build first)" >&2
    exit 1
fi

mkdir -p "$APP_DIR" "$DESKTOP_DIR" "$ICON_DIR" "$BIN_DIR"
rm -rf "$APP_DIR"
cp -a "$APP_IMAGE" "$APP_DIR"
cp -f "$ROOT/desktopApp/src/desktop-icons/icon-linux.png" "$ICON_DIR/cloudstream.png"
chmod +x "$APP_DIR/bin/CloudStream"
ln -sfn "$APP_DIR/bin/CloudStream" "$BIN_LINK"

EXEC_PATH="$APP_DIR/bin/CloudStream"
if [[ "$EXEC_PATH" == *" "* ]]; then
    EXEC_LINE="\"$EXEC_PATH\" %U"
else
    EXEC_LINE="$EXEC_PATH %U"
fi

cat > "$DESKTOP_FILE" <<EOF
[Desktop Entry]
Type=Application
Name=CloudStream
GenericName=Media Center
Comment=Extension-based media streaming client
Exec=$EXEC_LINE
Icon=cloudstream
Terminal=false
Categories=AudioVideo;Video;Player;
Keywords=stream;media;video;extensions;
StartupNotify=true
StartupWMClass=com-lagradost-cloudstream4-MainKt
EOF
chmod +x "$DESKTOP_FILE"

if command -v desktop-file-validate >/dev/null 2>&1; then
    desktop-file-validate "$DESKTOP_FILE"
fi

refresh_caches

echo "Installed CloudStream to $APP_DIR"
echo "Desktop entry: $DESKTOP_FILE"
echo "Icon: $ICON_DIR/cloudstream.png"
echo "Terminal command: cloudstream"
