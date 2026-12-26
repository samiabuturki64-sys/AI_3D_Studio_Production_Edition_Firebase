# Unity handoff

- Preferred: import GLB/glTF with a maintained package such as glTFast, then verify material and texture mapping.
- Alternative: export FBX from AI 3D Studio and import it into `Assets/Models/`.
- Verify units, forward/up axis, normals, UVs, texture maps, material shader compatibility, mesh collider needs, and polygon budget in the project's render pipeline.
- Keep a copy of the original GLB as the canonical source asset.
