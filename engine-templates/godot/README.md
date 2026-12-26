# Godot 4 handoff

1. Download the exported `.glb` from AI 3D Studio.
2. Copy it into `res://Assets/Models/`.
3. In the FileSystem dock, select the imported GLB and open the generated scene.
4. Drag the scene into your level or instantiate it from code:

```gdscript
var model_scene: PackedScene = load("res://Assets/Models/GeneratedAsset.glb")
var model_instance := model_scene.instantiate()
add_child(model_instance)
```

For `.gltf`, keep the `.bin` and texture files in the relative paths expected by the `.gltf` document. GLB is recommended for simple single-file handoff. Check scale, forward axis, material roughness/metallic maps, collision, and polygon count before shipping.
