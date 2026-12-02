#!/bin/sh
# Builds lib/spoutbridge.dll (Windows x64) from Linux with MinGW, using the
# official Spout2 SDK (BSD licence, https://github.com/leadedge/Spout2).
# Needs: x86_64-w64-mingw32-g++, git, and a JDK's include/ + include/win32 headers
# (set JNI_INCLUDE, e.g. to a copy of a Windows JDK's include folder).
set -e
cd "$(dirname "$0")"
[ -d Spout2 ] || git clone --depth 1 https://github.com/leadedge/Spout2.git
SDK=Spout2/SPOUTSDK
mkdir -p sdk
cp $SDK/SpoutDirectX/SpoutDX/SpoutDX.h $SDK/SpoutDirectX/SpoutDX/SpoutDX.cpp sdk/
for f in SpoutCommon SpoutDirectX SpoutSenderNames SpoutFrameCount SpoutCopy SpoutUtils SpoutSharedMemory; do
  cp $SDK/SpoutGL/$f.* sdk/
done
JNI_INCLUDE=${JNI_INCLUDE:-include}
x86_64-w64-mingw32-g++ -O2 -mssse3 -msse4.1 -shared -std=c++17 -static -static-libgcc -static-libstdc++ -DNDEBUG \
  -I "$JNI_INCLUDE" -I "$JNI_INCLUDE/win32" -I sdk spoutbridge.cpp \
  sdk/SpoutDX.cpp sdk/SpoutDirectX.cpp sdk/SpoutSenderNames.cpp sdk/SpoutFrameCount.cpp \
  sdk/SpoutCopy.cpp sdk/SpoutUtils.cpp sdk/SpoutSharedMemory.cpp \
  -o ../../lib/spoutbridge.dll \
  -ld3d11 -ldxgi -ld3dcompiler -lversion -lwinmm -lshlwapi -lole32 -luuid -lshell32 -lgdi32 -luser32 \
  -ladvapi32 -lcomdlg32 -lcomctl32
x86_64-w64-mingw32-strip ../../lib/spoutbridge.dll
echo "built lib/spoutbridge.dll"
