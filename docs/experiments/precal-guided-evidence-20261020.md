# Precal selection band supplied directly to radial

## Current contract

The selected white/green image pixels and visible cyan Precal mask form ONE bilateral binary union. The user explicitly requested this union as the input to polylines and removed other constructions from that active route. This supersedes the image-only guidance policy in commit 91da9be.

The union is composed once in bilateral ROI coordinates with the same precedence as the evidence panel. The resulting pixels are cropped into OD/OI ROIs without refitting either eye. Scale remains guess / 1.025; the bilateral translation and rotation are unchanged.

## Active route

Selected white/green + cyan -> dense contour extraction (RETR_LIST / CHAIN_APPROX_NONE, no area/perimeter/point-count veto) -> provenance annotation -> existing radial -> existing V9/V10. Single-point contours remain available for diagnostics but cannot create a radial segment. Contours describe the boundaries of the selected material; interior pixels of a thick band are not contour vertices.

Structural/noise classification and the periocular poly killer are bypassed while a valid bilateral selection is available. Without a valid band, the previous DNP extraction/filter route remains the fallback. The RGB image construction and NMS consultation that generated the white/green selection are unchanged.

Every poly point retains its source: DNP, RECOVERED (image NMS), or PROJECTED_PRECAL. Radial contacts and V9 input proposals keep this endpoint provenance. Projected Precal candidates now participate in the existing downstream algorithms; they are not relabeled as image-observed contacts. Ranking and metric-solving algorithms are unchanged.

## Exports

PRECAL_GUIDED_BINARY is the exact binary union used for contour extraction, without a text header. PRECAL_GUIDED_EVIDENCE colors DNP white, recovered NMS green, projected Precal cyan and rejected pixels dim red. PRECAL_GUIDED_POLYS shows all contour vertices delivered to radial using those origin colors. JSON explicitly records projectedPixelsFeedRadial and the bypassed filters, and includes full point coordinates/provenance.

## Evidence and checks

The supplied 11:46 capture contained 3,931 white DNP pixels, 11 green recovered pixels and 5,809 cyan pixels: 9,751 selected pixels in an 865 x 306 ROI. The old final-poly drawing contained only 2,073 unique image pixels. Logs showed structural filtering OD 50 -> 10 and OI 48 -> 18, followed by periocular rejection to 7 and 15. The selected band is now routed around these filters.

The actual Kotlin union core is replayed on the capture and must produce exactly 9,751 pixels with those three origin counts. OpenCV 4.13 replay produces 726 dense contours; 57 are isolated pixels. A total of 8,767 unique pixels lie on contour boundaries, while 984 are interior material pixels. No additional image points or synthetic connections are introduced by contour extraction.

14 pure tests and 9 Robolectric tests cover guidance, exact union roles, ROI crop offsets, bypass of legacy rejection, unchanged fallback, projected origin in exports, radial/V9 provenance and existing rendering regressions. Existing bilateral/projection tests are retained. Full Android tests and debug assembly run in the branch workflow. Final radial choices still require checking in the next device capture.
