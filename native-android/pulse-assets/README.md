# Pulse production assets

Upload the original `My120_Pulse_Animation_Pack.zip` in this directory (not extracted). This is a one-time developer action, never a customer step. The Android CI workflow verifies SHA-256, validates the archive and extracts the seven WebP sheets into app/src/main/assets/pulse before compilation. The native player prefers these bundled assets so the default mascot works without Internet or any manual import.

Approved pack SHA-256: `8c60688aa8ba66eff5492230dffcc00dd9dbade2ded433e3b1294436742ba014`.

Do not put patient data, credentials or private reports in this directory. Future optional downloadable content will use a separate asset catalog and integrity checks. No paid service required for this bundle.
