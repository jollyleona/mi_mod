extends RefCounted

const STORE_PATH := "user://dungeon_creator/templates.json"
const APP_VERSION := "0.8.0"

func ensure_defaults() -> void:
	if FileAccess.file_exists(STORE_PATH):
		return
	var directory := DirAccess.open("user://")
	if directory != null:
		directory.make_dir_recursive("dungeon_creator")
	_save_all(_build_defaults())

func load_all() -> Array:
	ensure_defaults()
	if not FileAccess.file_exists(STORE_PATH):
		return _build_defaults()
	var parsed: Variant = JSON.parse_string(FileAccess.get_file_as_string(STORE_PATH))
	if parsed is Array:
		var result: Array = []
		for item in parsed:
			if item is Dictionary and item.has("id") and item.has("data"):
				result.append(item)
		return result
	return _build_defaults()

func create_template(template_name: String, data: Dictionary) -> String:
	var items := load_all()
	var template_id := "template_%d" % int(Time.get_unix_time_from_system())
	items.append({"id": template_id, "name": template_name.strip_edges(), "built_in": false, "data": data.duplicate(true)})
	_save_all(items)
	return template_id

func update_template(template_id: String, template_name: String, data: Dictionary) -> bool:
	var items := load_all()
	for item in items:
		if str(item.get("id", "")) == template_id:
			item["name"] = template_name.strip_edges()
			item["data"] = data.duplicate(true)
			item["built_in"] = false
			_save_all(items)
			return true
	return false

func delete_template(template_id: String) -> bool:
	var items := load_all()
	for i in range(items.size()):
		if str(items[i].get("id", "")) == template_id:
			items.remove_at(i)
			_save_all(items)
			return true
	return false

func _save_all(items: Array) -> void:
	var directory := DirAccess.open("user://")
	if directory != null:
		directory.make_dir_recursive("dungeon_creator")
	var file := FileAccess.open(STORE_PATH, FileAccess.WRITE)
	if file == null:
		push_error("No se pudo guardar la biblioteca de plantillas.")
		return
	file.store_string(JSON.stringify(items, "\t"))
	file.close()

func _build_defaults() -> Array:
	return [
		{"id":"starter_room","name":"Sala básica","built_in":true,"data":_room_data(9,9,4,true)},
		{"id":"stone_corridor","name":"Pasillo","built_in":true,"data":_corridor_data()},
		{"id":"watchtower","name":"Torre de vigilancia","built_in":true,"data":_tower_data()},
		{"id":"grand_stairs","name":"Escalinata","built_in":true,"data":_stairs_data()},
		{"id":"open_courtyard","name":"Patio abierto","built_in":true,"data":_courtyard_data()}
	]

func _room_data(width: int, depth: int, height: int, roof: bool) -> Dictionary:
	var blocks: Array = []
	for x in range(width):
		for z in range(depth):
			_add_block(blocks, x, 0, z, "minecraft:stone_bricks", "Suelo")
			if x == 0 or x == width - 1 or z == 0 or z == depth - 1:
				for y in range(1, height):
					if z == 0 and x >= width / 2.0 - 1 and x <= width / 2.0 and y <= 2:
						continue
					_add_block(blocks, x, y * 2, z, "minecraft:stone_bricks", "Paredes")
				if roof:
					_add_block(blocks, x, height * 2, z, "minecraft:stone_brick_slab", "Techo")
	return _data(Vector3i(width, height + 1, depth), blocks)

func _corridor_data() -> Dictionary:
	var blocks: Array = []
	for z in range(15):
		for x in range(5):
			_add_block(blocks, x, 0, z, "minecraft:stone_bricks", "Suelo")
			if x == 0 or x == 4:
				for y in range(1, 4):
					_add_block(blocks, x, y * 2, z, "minecraft:stone_bricks", "Paredes")
			if z == 0 or z == 14:
				for y in range(1, 4):
					_add_block(blocks, x, y * 2, z, "minecraft:stone_bricks", "Paredes")
			if y_unused():
				pass
			if z % 3 == 0:
				_add_block(blocks, x, 8, z, "minecraft:stone_brick_slab", "Techo")
	return _data(Vector3i(5, 5, 15), blocks)

func _tower_data() -> Dictionary:
	var blocks: Array = []
	for x in range(9):
		for z in range(9):
			_add_block(blocks, x, 0, z, "minecraft:stone_bricks", "Suelo")
			if x == 0 or x == 8 or z == 0 or z == 8:
				for y in range(1, 7):
					if y % 3 != 0:
						_add_block(blocks, x, y * 2, z, "minecraft:stone_bricks", "Paredes")
			if x in [0,8] and z in [0,8]:
				for y in range(1, 8):
					_add_block(blocks, x, y * 2, z, "minecraft:stone_bricks", "Paredes")
	for x in range(9):
		for z in range(9):
			_add_block(blocks, x, 14, z, "minecraft:stone_brick_slab", "Techo")
	return _data(Vector3i(9, 8, 9), blocks)

func _stairs_data() -> Dictionary:
	var blocks: Array = []
	for step in range(10):
		for x in range(5):
			for z in range(step + 1):
				_add_block(blocks, x, step * 2, z, "minecraft:stone_bricks", "Suelo")
	return _data(Vector3i(5, 10, 10), blocks)

func _courtyard_data() -> Dictionary:
	var blocks: Array = []
	for x in range(15):
		for z in range(15):
			_add_block(blocks, x, 0, z, "minecraft:mossy_stone_bricks" if (x + z) % 4 == 0 else "minecraft:stone_bricks", "Suelo")
			if x in [0,14] or z in [0,14]:
				_add_block(blocks, x, 2, z, "minecraft:stone_bricks", "Paredes")
				if x in [0,14] and z in [0,14]:
					for y in range(2, 5):
						_add_block(blocks, x, y * 2, z, "minecraft:stone_bricks", "Paredes")
	return _data(Vector3i(15, 5, 15), blocks)

func _data(dimensions: Vector3i, blocks: Array) -> Dictionary:
	return {"format":"mi_mod_room","format_version":1,"application_version":APP_VERSION,"minecraft":"java","minecraft_version":"1.21.1","coordinate_unit":"block","slab_y_unit":"half_block","origin":[0,0,0],"size":[dimensions.x,dimensions.y,dimensions.z],"blocks":blocks,"doors":[]}

func _add_block(blocks: Array, x: int, y_half: int, z: int, block_id: String, layer: String) -> void:
	var properties: Dictionary = {}
	if block_id.ends_with("_slab"):
		properties["type"] = "bottom"
	blocks.append({"pos":[x,y_half,z],"id":block_id,"properties":properties,"layer":layer})

func y_unused() -> bool:
	return false
