# Pausify 3D Models Guide

## Drop Raw Files Here
Put your raw `.glb`, `.gltf`, `.obj`, or `.blend` files in this folder (`assets/models_raw/`).

## Packaged Android Assets Location
Only `.glb` files inside **`app/src/main/assets/models/`** are bundled into the Android APK.

Use these exact filenames (any missing file automatically falls back to the built-in interactive dotted 3D renderer):

| Filename | When Shown |
| --- | --- |
| `sphere.glb` | Phone speaker / no external audio device connected (or `SPHERE` mode) |
| `earbuds.glb` | TWS / wireless earbuds connected (`AUTO` mode) |
| `headphones.glb` | Over-ear Bluetooth headphones connected (or `AUDIO` mode) |
| `wired.glb` | 3.5mm / USB-C wired earphones or headphones connected (`AUTO` mode) |
| `speaker.glb` | External Bluetooth / LE Audio speaker connected (`AUTO` mode) |
| `prism.glb` | `PRISM` mode |

### Recommended Export Settings (Blender / Sketchfab)
- Format: **`.glb`** (glTF 2.0 binary)
- Orientation: **Y-up**, front facing **+Z**
- Size: aim for **< 1–3 MB** per model (compressed textures, clean low/mid-poly silhouette)
