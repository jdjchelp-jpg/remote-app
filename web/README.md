# BeamRemote Web

Open `index.html` in a browser or serve this directory with `python -m http.server 8080`.

This is the laptop control surface. It currently provides the complete remote UX and device selection flow; the `send()` function in `app.js` is the integration point for a local WebSocket/HTTP bridge to the Android protocol drivers.
