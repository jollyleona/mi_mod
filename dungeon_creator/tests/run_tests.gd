extends SceneTree

func _initialize() -> void:
	call_deferred("_run_tests")

func _check(condition: bool, message: String) -> bool:
	if condition:
		return true
	printerr("FAIL: " + message)
	quit(1)
	return false

func _run_tests() -> void:
	print("TEST: load editor scene")
	var packed := load("res://scenes/main.tscn") as PackedScene
	if not _check(packed != null, "No se pudo cargar la escena principal."):
		return

	var editor := packed.instantiate()
	root.add_child(editor)
	await process_frame
	await process_frame

	print("TEST: vanilla block registry")
	var catalog: Array = editor.get("block_catalog")
	if not _check(catalog.size() == 1060, "El catálogo no contiene 1.060 bloques."):
		return

	print("TEST: block placement and slab half-height")
	if not _check(bool(editor.call("_place_block", Vector3i(1, 0, 2), "minecraft:stone")), "No se pudo colocar piedra."):
		return
	if not _check(bool(editor.call("_place_block", Vector3i(2, 0, 2), "minecraft:oak_slab", {"type":"bottom"})), "No se pudo colocar losa inferior."):
		return
	if not _check(bool(editor.call("_place_block", Vector3i(3, 1, 2), "minecraft:oak_slab", {"type":"top"})), "No se pudo colocar losa superior."):
		return
	var placed: Dictionary = editor.get("placed_blocks")
	if not _check(placed.size() == 3, "Los bloques o las losas no se han guardado."):
		return

	print("TEST: .mroom save and load")
	var doors: Array = editor.get("room_doors")
	doors.append({"side":"north","pos":[1,0,2],"width":3,"height":3})
	var room_path := "user://test-room.mroom"
	editor.call("_save_room_to_path", room_path)
	if not _check(FileAccess.file_exists(room_path), "No se creó el archivo .mroom."):
		return
	var room_data: Variant = JSON.parse_string(FileAccess.get_file_as_string(room_path))
	if not _check(room_data is Dictionary and room_data.get("format","") == "mi_mod_room", "El archivo .mroom no contiene un encabezado válido."):
		return
	if not _check(room_data.get("blocks", []).size() == 3, "El .mroom no contiene los tres bloques."):
		return
	if not _check(room_data.get("doors", []).size() == 1, "El .mroom no conserva la entrada."):
		return

	editor.call("_load_room_from_path", room_path)
	placed = editor.get("placed_blocks")
	if not _check(placed.size() == 3, "La carga del .mroom no restaura los tres bloques."):
		return
	if not _check(placed.has(Vector3i(3, 1, 2)), "La losa superior no conserva su altura de medio bloque."):
		return

	print("TEST: NBT structure serialization and gzip")
	var nbt: PackedByteArray = editor.call("_build_nbt_bytes")
	if not _check(nbt.size() > 40, "El NBT generado es demasiado pequeño."):
		return
	if not _check(nbt[0] == 10 and nbt[1] == 0 and nbt[2] == 0, "El NBT no inicia con TAG_Compound sin nombre."):
		return
	var nbt_path := "user://test-room.nbt"
	editor.call("_export_nbt_to_path", nbt_path)
	var raw := FileAccess.open(nbt_path, FileAccess.READ)
	if not _check(raw != null, "No se creó el fichero NBT comprimido."):
		return
	var gzip_header_ok := raw.get_8() == 31 and raw.get_8() == 139
	raw.close()
	if not _check(gzip_header_ok, "El fichero NBT no tiene cabecera GZIP."):
		return

	var compressed := FileAccess.open_compressed(nbt_path, FileAccess.READ, FileAccess.COMPRESSION_GZIP)
	if not _check(compressed != null, "No se pudo abrir el NBT comprimido."):
		return
	var restored := PackedByteArray()
	var read_count := 0
	while not compressed.eof_reached() and read_count < 32:
		var chunk := compressed.get_buffer(4096)
		if chunk.is_empty():
			break
		restored.append_array(chunk)
		read_count += 1
	compressed.close()
	if not _check(restored == nbt, "El NBT descomprimido no coincide con los datos originales."):
		return

	print("PASS: catálogo, bloques, losas a media altura, guardado/carga .mroom, puertas y NBT GZIP.")
	editor.queue_free()
	quit(0)
