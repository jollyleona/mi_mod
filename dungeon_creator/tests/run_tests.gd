extends SceneTree

func _initialize() -> void:
	call_deferred("_run_tests")

func _run_tests() -> void:
	var packed := load("res://scenes/main.tscn") as PackedScene
	assert(packed != null, "No se pudo cargar la escena.")
	var editor := packed.instantiate()
	root.add_child(editor)
	await process_frame
	await process_frame

	assert(editor.block_catalog.size() == 1060, "El catálogo no contiene 1.060 bloques.")
	assert(editor._place_block(Vector3i(1, 0, 2), "minecraft:stone"), "No se pudo colocar piedra.")
	assert(editor._place_block(Vector3i(2, 0, 2), "minecraft:oak_slab", {"type":"bottom"}), "No se pudo colocar losa inferior.")
	assert(editor._place_block(Vector3i(3, 1, 2), "minecraft:oak_slab", {"type":"top"}), "No se pudo colocar losa superior.")
	assert(editor.placed_blocks.size() == 3, "Los bloques o las losas no se han guardado.")
	editor.room_doors.append({"side":"north","pos":[1,0,2],"width":3,"height":3})

	var data: Variant = JSON.parse_string(editor._serialize_room())
	assert(data is Dictionary, "El .mroom no es JSON válido.")
	assert(data.get("format") == "mi_mod_room", "Falta el identificador de formato.")
	assert(data.get("doors", []).size() == 1, "No se serializó la entrada.")
	assert(data.get("blocks", []).size() == 3, "No se serializaron todos los bloques.")

	var nbt: PackedByteArray = editor._build_nbt_bytes()
	assert(nbt.size() > 40, "El NBT generado es demasiado pequeño.")
	assert(nbt[0] == 10 and nbt[1] == 0 and nbt[2] == 0, "El NBT no inicia con TAG_Compound sin nombre.")
	var nbt_path := "user://test-room.nbt"
	editor._export_nbt_to_path(nbt_path)
	var raw := FileAccess.open(nbt_path, FileAccess.READ)
	assert(raw != null, "No se creó el NBT comprimido.")
	assert(raw.get_8() == 31 and raw.get_8() == 139, "El fichero no tiene cabecera GZIP.")
	raw.close()
	var compressed := FileAccess.open_compressed(nbt_path, FileAccess.READ, FileAccess.COMPRESSION_GZIP)
	assert(compressed != null, "No se pudo descomprimir el NBT.")
	var restored := compressed.get_buffer(compressed.get_length())
	compressed.close()
	assert(restored == nbt, "El NBT descomprimido no coincide con los datos originales.")

	print("PASS: catálogo, bloques, losas, formato .mroom, puertas y NBT GZIP.")
	editor.queue_free()
	quit(0)
