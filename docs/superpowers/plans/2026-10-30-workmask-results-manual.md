# Corrected common pose in Results and manual BOX

Goal: compute a per-capture bridge scale correction and use the resulting common
pose, X/Y metric conversion, usual Results crop and manual editor consistently.

- Derive factor from observed RGB bridge / Precal reference; apply to both axes
  about the registered bridge midpoint. No fixed 2.7%, no per-eye rotation.
- Preserve raw bridge, scale and fit diagnostics. Bridge is now calibration,
  not independent post-calibration validation. Missing/unreliable contacts reject.
- Keep coverage failures explicit. Publish experimental metrics for an otherwise
  supported pose (six sectors per eye) even if coverage alone fails; never call
  those measurements clinically validated or official RGB matches.
- Share full global-photo-to-mm affine between automatic and manual metrics.
  Manual BOX edits change visible geometry with no new rotation; retain the
  calibrated conversion and bypass old V10/Z processing for this session type.
- Reuse Results renderer with final contours and actual bridge contacts. Create
  the editable snapshot from this same pose and original RGB crop.
- Verify affine scaling, anisotropy/mirror, automatic/manual parity, session
  round-trip and compilation where the Android environment permits.
