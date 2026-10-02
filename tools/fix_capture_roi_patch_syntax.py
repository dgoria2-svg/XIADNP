from pathlib import Path

path = Path('tools/patch_capture_roi_alignment.py')
lines = path.read_text(encoding='utf-8').splitlines(keepends=True)
fixed_old = False
fixed_new = False

for i, line in enumerate(lines):
    if "jpe?g$\"" in line and "(?:png|jpe?g)" not in line:
        lines[i] = "    '(TORCH_ON|TORCH_OFF|UNKNOWN)\\\\\\\\.jpe?g$\",',\n"
        fixed_old = True
    elif "(?:png|jpe?g)$\"" in line:
        lines[i] = "    '(TORCH_ON|TORCH_OFF|UNKNOWN)\\\\\\\\.(?:png|jpe?g)$\",',\n"
        fixed_new = True

if not (fixed_old and fixed_new):
    raise SystemExit(f'could not repair regex source lines old={fixed_old} new={fixed_new}')

path.write_text(''.join(lines), encoding='utf-8')
print('repaired patch script regex string literals')
