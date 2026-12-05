extends Control

const CATALOG_PATH := "res://data/blocks_1_21_1.json"
const APP_VERSION := "0.2.0"
const AIR_IDS := ["minecraft:air", "minecraft:cave_air", "minecraft:void_air"]

var block_catalog: Array = []
var visible_catalog: Array = []
var icon_cache: Dictionary = {}
var selected_block_id := "minecraft:stone"
var selected_block_name := "Stone"
var current_tool := "place"
var placed_blocks: Dictionary = {}
var block_nodes: Dictionary = {}
var selected_grid_pos: Variant = null

var world_viewport: SubViewport
var viewport_container: SubViewportContainer
var world_root: Node3D
var camera: Camera3D
var block_list: ItemList
var search_field: LineEdit
var catalog_count_label: Label
var selected_block_label: Label
var tool_status_label: Label
var toolbar_buttons: Dictionary = {}

var camera_target := Vector3(8.0, 0.0, 8.0)
var camera_yaw := deg_to_rad(38.0)
var camera_pitch := deg_to_rad(38.0)
var camera_distance := 27.0
var orbiting := false
var panning := false

func _ready() -> void:
	_load_catalog()
	_build_interface()
	_build_world()
	_refresh_catalog()
	_set_tool("place")
	_update_camera()
	_update_selected_block_label()
	_set_status("Listo. Selecciona un bloque y haz clic en el suelo para colocarlo.")

func _load_catalog() -> void:
	if not FileAccess.file_exists(CATALOG_PATH):
		push_error("No se encontró el catálogo de bloques: " + CATALOG_PATH)
		return
	var parsed: Variant = JSON.parse_string(FileAccess.get_file_as_string(CATALOG_PATH))
	if not (parsed is Dictionary):
		push_error("El catálogo de bloques no tiene un formato válido.")
		return
	var blocks: Variant = parsed.get("blocks", [])
	if blocks is Array:
		block_catalog = blocks
	else:
		push_error("La propiedad 'blocks' del catálogo no es una lista.")

func _build_interface() -> void:
	var background := ColorRect.new()
	background.color = Color("#171a20")
	background.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	background.mouse_filter = Control.MOUSE_FILTER_IGNORE
	add_child(background)

	var margin := MarginContainer.new()
	margin.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	margin.add_theme_constant_override("margin_left", 12)
	margin.add_theme_constant_override("margin_top", 12)
	margin.add_theme_constant_override("margin_right", 12)
	margin.add_theme_constant_override("margin_bottom", 12)
	add_child(margin)

	var layout := HBoxContainer.new()
	layout.add_theme_constant_override("separation", 10)
	margin.add_child(layout)

	# The left side is intentionally empty, as requested.
	var empty_left := Control.new()
	empty_left.custom_minimum_size = Vector2(24, 0)
	layout.add_child(empty_left)

	var center := VBoxContainer.new()
	center.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	center.size_flags_vertical = Control.SIZE_EXPAND_FILL
	center.add_theme_constant_override("separation", 8)
	layout.add_child(center)

	var header := HBoxContainer.new()
	header.custom_minimum_size = Vector2(0, 42)
	center.add_child(header)

	var title := Label.new()
	title.text = "MI MOD  /  DUNGEON CREATOR"
	title.add_theme_font_size_override("font_size", 19)
	title.add_theme_color_override("font_color", Color("#f1f3f5"))
	header.add_child(title)

	var header_spacer := Control.new()
	header_spacer.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	header.add_child(header_spacer)

	var version_label := Label.new()
	version_label.text = "v" + APP_VERSION + "  ·  Minecraft Java 1.21.1"
	version_label.add_theme_color_override("font_color", Color("#aeb6c2"))
	header.add_child(version_label)

	viewport_container = SubViewportContainer.new()
	viewport_container.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	viewport_container.size_flags_vertical = Control.SIZE_EXPAND_FILL
	viewport_container.stretch = true
	viewport_container.mouse_filter = Control.MOUSE_FILTER_STOP
	viewport_container.custom_minimum_size = Vector2(0, 360)
	viewport_container.gui_input.connect(_on_viewport_gui_input)
	center.add_child(viewport_container)

	world_viewport = SubViewport.new()
	world_viewport.size = Vector2i(1280, 720)
	world_viewport.render_target_update_mode = SubViewport.UPDATE_ALWAYS
	world_viewport.handle_input_locally = false
	viewport_container.add_child(world_viewport)

	var toolbar_panel := PanelContainer.new()
	toolbar_panel.custom_minimum_size = Vector2(0, 72)
	toolbar_panel.add_theme_stylebox_override("panel", _panel_style("#222832", 10))
	center.add_child(toolbar_panel)

	var toolbar := HBoxContainer.new()
	toolbar.add_theme_constant_override("separation", 7)
	toolbar_panel.add_child(toolbar)

	var tool_title := Label.new()
	tool_title.text = "HERRAMIENTAS"
	tool_title.add_theme_color_override("font_color", Color("#9ea9b7"))
	tool_title.add_theme_font_size_override("font_size", 11)
	toolbar.add_child(tool_title)

	_add_tool_button(toolbar, "Seleccionar  [V]", "select")
	_add_tool_button(toolbar, "Colocar  [B]", "place")
	_add_tool_button(toolbar, "Eliminar  [X]", "erase")

	var divider := VSeparator.new()
	toolbar.add_child(divider)

	selected_block_label = Label.new()
	selected_block_label.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	selected_block_label.text = "Bloque: minecraft:stone"
	selected_block_label.add_theme_color_override("font_color", Color("#e8edf4"))
	selected_block_label.clip_text = true
	toolbar.add_child(selected_block_label)

	tool_status_label = Label.new()
	tool_status_label.custom_minimum_size = Vector2(140, 0)
	tool_status_label.clip_text = true
	tool_status_label.add_theme_color_override("font_color", Color("#9ea9b7"))
	tool_status_label.add_theme_font_size_override("font_size", 11)
	tool_status_label.text = "1×1"
	toolbar.add_child(tool_status_label)

	var catalog_panel := PanelContainer.new()
	catalog_panel.custom_minimum_size = Vector2(330, 0)
	catalog_panel.add_theme_stylebox_override("panel", _panel_style("#20252d", 10))
	layout.add_child(catalog_panel)

	var catalog_column := VBoxContainer.new()
	catalog_column.add_theme_constant_override("separation", 8)
	catalog_panel.add_child(catalog_column)

	var catalog_title := Label.new()
	catalog_title.text = "CATÁLOGO DE BLOQUES"
	catalog_title.add_theme_font_size_override("font_size", 15)
	catalog_title.add_theme_color_override("font_color", Color("#f1f3f5"))
	catalog_column.add_child(catalog_title)

	var catalog_version := Label.new()
	catalog_version.text = "Minecraft Java Edition 1.21.1"
	catalog_version.add_theme_font_size_override("font_size", 11)
	catalog_version.add_theme_color_override("font_color", Color("#aeb6c2"))
	catalog_column.add_child(catalog_version)

	search_field = LineEdit.new()
	search_field.placeholder_text = "Buscar por nombre o identificador..."
	search_field.clear_button_enabled = true
	search_field.custom_minimum_size = Vector2(0, 36)
	search_field.text_changed.connect(_on_search_changed)
	catalog_column.add_child(search_field)

	catalog_count_label = Label.new()
	catalog_count_label.add_theme_font_size_override("font_size", 11)
	catalog_count_label.add_theme_color_override("font_color", Color("#aeb6c2"))
	catalog_column.add_child(catalog_count_label)

	block_list = ItemList.new()
	block_list.size_flags_vertical = Control.SIZE_EXPAND_FILL
	block_list.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	block_list.icon_mode = ItemList.ICON_MODE_LEFT
	block_list.fixed_icon_size = Vector2i(26, 26)
	block_list.max_text_lines = 2
	block_list.select_mode = ItemList.SELECT_SINGLE
	block_list.add_theme_font_size_override("font_size", 12)
	block_list.add_theme_constant_override("v_separation", 5)
	block_list.item_selected.connect(_on_catalog_item_selected)
	catalog_column.add_child(block_list)

	var hint := Label.new()
	hint.text = "Los iconos son muestras de color provisionales.\nLos identificadores corresponden al registro vanilla."
	hint.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	hint.add_theme_font_size_override("font_size", 10)
	hint.add_theme_color_override("font_color", Color("#8793a2"))
	catalog_column.add_child(hint)

func _panel_style(color_hex: String, radius: int) -> StyleBoxFlat:
	var style := StyleBoxFlat.new()
	style.bg_color = Color(color_hex)
	style.corner_radius_top_left = radius
	style.corner_radius_top_right = radius
	style.corner_radius_bottom_left = radius
	style.corner_radius_bottom_right = radius
	style.content_margin_left = 10
	style.content_margin_right = 10
	style.content_margin_top = 10
	style.content_margin_bottom = 10
	return style

func _add_tool_button(parent: HBoxContainer, label_text: String, tool_name: String) -> void:
	var button := Button.new()
	button.text = label_text
	button.toggle_mode = true
	button.custom_minimum_size = Vector2(112, 42)
	button.pressed.connect(func() -> void: _set_tool(tool_name))
	parent.add_child(button)
	toolbar_buttons[tool_name] = button

func _build_world() -> void:
	world_root = Node3D.new()
	world_root.name = "EditorWorld"
	world_viewport.add_child(world_root)

	var environment := Environment.new()
	environment.background_mode = Environment.BG_COLOR
	environment.background_color = Color("#303945")
	environment.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
	environment.ambient_light_color = Color("#cbd5e1")
	environment.ambient_light_energy = 0.65
	var world_environment := WorldEnvironment.new()
	world_environment.environment = environment
	world_root.add_child(world_environment)

	var sun := DirectionalLight3D.new()
	sun.rotation_degrees = Vector3(-52.0, -32.0, 0.0)
	sun.light_energy = 1.25
	sun.shadow_enabled = true
	world_root.add_child(sun)

	camera = Camera3D.new()
	camera.current = true
	camera.fov = 52.0
	world_root.add_child(camera)

	_create_floor_and_grid()

func _create_floor_and_grid() -> void:
	var floor_mesh := MeshInstance3D.new()
	var plane := PlaneMesh.new()
	plane.size = Vector2(48.0, 48.0)
	floor_mesh.mesh = plane
	floor_mesh.position = Vector3(8.0, -0.07, 8.0)
	var floor_material := StandardMaterial3D.new()
	floor_material.albedo_color = Color("#8b929b")
	floor_material.roughness = 1.0
	floor_mesh.material_override = floor_material
	world_root.add_child(floor_mesh)

	var floor_body := StaticBody3D.new()
	floor_body.name = "BuildFloor"
	floor_body.position = Vector3(8.0, -0.1, 8.0)
	var floor_shape := CollisionShape3D.new()
	var box_shape := BoxShape3D.new()
	box_shape.size = Vector3(48.0, 0.2, 48.0)
	floor_shape.shape = box_shape
	floor_body.add_child(floor_shape)
	world_root.add_child(floor_body)

	var grid_mesh := ImmediateMesh.new()
	var grid_material := StandardMaterial3D.new()
	grid_material.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	grid_material.albedo_color = Color(0.18, 0.21, 0.25, 0.72)
	grid_material.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA
	grid_mesh.surface_begin(Mesh.PRIMITIVE_LINES, grid_material)
	for x in range(-16, 33):
		grid_mesh.surface_add_vertex(Vector3(float(x), 0.006, -16.0))
		grid_mesh.surface_add_vertex(Vector3(float(x), 0.006, 32.0))
	for z in range(-16, 33):
		grid_mesh.surface_add_vertex(Vector3(-16.0, 0.006, float(z)))
		grid_mesh.surface_add_vertex(Vector3(32.0, 0.006, float(z)))
	grid_mesh.surface_end()
	var grid_instance := MeshInstance3D.new()
	grid_instance.mesh = grid_mesh
	world_root.add_child(grid_instance)

func _update_camera() -> void:
	if camera == null:
		return
	var direction := Vector3(
		sin(camera_yaw) * cos(camera_pitch),
		sin(camera_pitch),
		cos(camera_yaw) * cos(camera_pitch)
	)
	camera.position = camera_target + direction * camera_distance
	camera.look_at(camera_target, Vector3.UP)

func _on_viewport_gui_input(event: InputEvent) -> void:
	if event is InputEventMouseButton:
		var mouse_event := event as InputEventMouseButton
		if mouse_event.button_index == MOUSE_BUTTON_RIGHT:
			orbiting = mouse_event.pressed
			viewport_container.accept_event()
		elif mouse_event.button_index == MOUSE_BUTTON_MIDDLE:
			panning = mouse_event.pressed
			viewport_container.accept_event()
		elif mouse_event.pressed and mouse_event.button_index == MOUSE_BUTTON_WHEEL_UP:
			camera_distance = clampf(camera_distance * 0.88, 4.0, 70.0)
			_update_camera()
			viewport_container.accept_event()
		elif mouse_event.pressed and mouse_event.button_index == MOUSE_BUTTON_WHEEL_DOWN:
			camera_distance = clampf(camera_distance * 1.13, 4.0, 70.0)
			_update_camera()
			viewport_container.accept_event()
		elif mouse_event.pressed and mouse_event.button_index == MOUSE_BUTTON_LEFT:
			_handle_world_click(mouse_event.position)
			viewport_container.accept_event()
	elif event is InputEventMouseMotion:
		var motion := event as InputEventMouseMotion
		if orbiting:
			camera_yaw -= motion.relative.x * 0.009
			camera_pitch = clampf(camera_pitch + motion.relative.y * 0.009, deg_to_rad(12.0), deg_to_rad(82.0))
			_update_camera()
			viewport_container.accept_event()
		elif panning:
			var right := camera.global_transform.basis.x
			var up := camera.global_transform.basis.y
			camera_target += (-right * motion.relative.x + up * motion.relative.y) * camera_distance * 0.0015
			_update_camera()
			viewport_container.accept_event()

func _handle_world_click(mouse_position: Vector2) -> void:
	if camera == null:
		return
	var container_size := viewport_container.size
	var scaled_position := Vector2(
		mouse_position.x * float(world_viewport.size.x) / maxf(container_size.x, 1.0),
		mouse_position.y * float(world_viewport.size.y) / maxf(container_size.y, 1.0)
	)
	var ray_origin := camera.project_ray_origin(scaled_position)
	var ray_direction := camera.project_ray_normal(scaled_position)
	var query := PhysicsRayQueryParameters3D.create(ray_origin, ray_origin + ray_direction * 250.0)
	var hit := camera.get_world_3d().direct_space_state.intersect_ray(query)
	if hit.is_empty():
		return

	var collider: Object = hit.get("collider")
	var is_block := collider is StaticBody3D and (collider as StaticBody3D).has_meta("grid_pos")
	var hit_position: Vector3 = hit.get("position", Vector3.ZERO)
	var hit_normal: Vector3 = hit.get("normal", Vector3.UP)

	if current_tool == "erase":
		if is_block:
			var existing_position: Vector3i = (collider as StaticBody3D).get_meta("grid_pos")
			_remove_block(existing_position)
			_set_status("Bloque eliminado en " + _position_text(existing_position))
		else:
			_set_status("No hay ningún bloque en esa posición.")
		return

	if current_tool == "select":
		if is_block:
			selected_grid_pos = (collider as StaticBody3D).get_meta("grid_pos")
			var selected_id: String = placed_blocks.get(selected_grid_pos, "minecraft:unknown")
			_set_status("Seleccionado " + selected_id + " en " + _position_text(selected_grid_pos))
		else:
			selected_grid_pos = null
			_set_status("Selección quitada.")
		return

	if current_tool == "place":
		var target_position: Vector3i
		if is_block:
			target_position = Vector3i(
				floori(hit_position.x + hit_normal.x * 0.01),
				floori(hit_position.y + hit_normal.y * 0.01),
				floori(hit_position.z + hit_normal.z * 0.01)
			)
		else:
			target_position = Vector3i(floori(hit_position.x), 0, floori(hit_position.z))
		if _place_block(target_position, selected_block_id):
			_set_status("Colocado " + selected_block_id + " en " + _position_text(target_position))

func _place_block(grid_position: Vector3i, block_id: String) -> bool:
	if grid_position.y < 0:
		_set_status("No se pueden colocar bloques por debajo de Y=0 en esta versión.")
		return false
	if block_id in AIR_IDS:
		_set_status("El aire no se coloca como bloque. Usa la herramienta Eliminar.")
		return false
	if placed_blocks.has(grid_position):
		_set_status("Esa casilla ya está ocupada.")
		return false

	var body := StaticBody3D.new()
	body.name = "Block_" + str(grid_position.x) + "_" + str(grid_position.y) + "_" + str(grid_position.z)
	body.position = Vector3(grid_position) + Vector3(0.5, 0.5, 0.5)
	body.set_meta("grid_pos", grid_position)
	body.set_meta("block_id", block_id)

	var shape_node := CollisionShape3D.new()
	var shape := BoxShape3D.new()
	shape.size = Vector3.ONE
	shape_node.shape = shape
	body.add_child(shape_node)

	var mesh_node := MeshInstance3D.new()
	var cube := BoxMesh.new()
	cube.size = Vector3.ONE
	mesh_node.mesh = cube
	var material := StandardMaterial3D.new()
	material.albedo_color = _color_for_block(block_id)
	material.roughness = 0.92
	material.metallic = 0.0
	mesh_node.material_override = material
	body.add_child(mesh_node)

	world_root.add_child(body)
	placed_blocks[grid_position] = block_id
	block_nodes[grid_position] = body
	return true

func _remove_block(grid_position: Vector3i) -> void:
	if not block_nodes.has(grid_position):
		return
	var node: Node3D = block_nodes[grid_position]
	block_nodes.erase(grid_position)
	placed_blocks.erase(grid_position)
	node.queue_free()
	if selected_grid_pos == grid_position:
		selected_grid_pos = null

func _color_for_block(block_id: String) -> Color:
	var key := block_id.to_lower()
	if key.contains("stone") or key.contains("andesite") or key.contains("diorite"):
		return Color("#858b91")
	if key.contains("deepslate") or key.contains("blackstone") or key.contains("basalt"):
		return Color("#4c505a")
	if key.contains("dirt") or key.contains("mud") or key.contains("sand"):
		return Color("#a58b62")
	if key.contains("grass") or key.contains("leaves") or key.contains("moss"):
		return Color("#6d985b")
	if key.contains("wood") or key.contains("planks") or key.contains("log"):
		return Color("#a77b4c")
	if key.contains("ore") or key.contains("raw_"):
		return Color("#a9a9a2")
	if key.contains("gold") or key.contains("honey"):
		return Color("#d6ad43")
	if key.contains("diamond") or key.contains("prismarine"):
		return Color("#4dbbb1")
	if key.contains("water") or key.contains("ice"):
		return Color("#65a9cf")
	if key.contains("nether") or key.contains("crimson") or key.contains("netherrack"):
		return Color("#a4514b")
	var hue := float(posmod(key.hash(), 360)) / 360.0
	return Color.from_hsv(hue, 0.28, 0.78)

func _icon_for_block(block_id: String) -> Texture2D:
	if icon_cache.has(block_id):
		return icon_cache[block_id]
	var image := Image.create(26, 26, false, Image.FORMAT_RGBA8)
	var base := _color_for_block(block_id)
	for y in range(26):
		for x in range(26):
			var shade := 0.78 + 0.22 * (1.0 - float(y) / 25.0)
			var border := x == 0 or y == 0 or x == 25 or y == 25
			var pixel := base.darkened(0.28) if border else Color(base.r * shade, base.g * shade, base.b * shade, 1.0)
			image.set_pixel(x, y, pixel)
	var texture := ImageTexture.create_from_image(image)
	icon_cache[block_id] = texture
	return texture

func _on_search_changed(_new_text: String) -> void:
	_refresh_catalog()

func _refresh_catalog() -> void:
	if block_list == null:
		return
	block_list.clear()
	visible_catalog.clear()
	var query := ""
	if search_field != null:
		query = search_field.text.strip_edges().to_lower()
	for entry in block_catalog:
		var block_id: String = str(entry.get("id", ""))
		var block_name: String = str(entry.get("name", ""))
		var searchable := (block_id + " " + block_name + " " + str(entry.get("category", ""))).to_lower()
		if query.is_empty() or searchable.contains(query):
			var index := block_list.add_item(block_name + "\n" + block_id, _icon_for_block(block_id))
			block_list.set_item_tooltip(index, _block_tooltip(entry))
			block_list.set_item_metadata(index, block_id)
			visible_catalog.append(entry)
	catalog_count_label.text = "%d bloques registrados · %d resultados" % [block_catalog.size(), visible_catalog.size()]
	var selected_index := -1
	for i in range(visible_catalog.size()):
		if str(visible_catalog[i].get("id", "")) == selected_block_id:
			selected_index = i
			break
	if selected_index >= 0:
		block_list.select(selected_index)

func _block_tooltip(entry: Dictionary) -> String:
	var states: Array = entry.get("states", [])
	var state_names: Array[String] = []
	for state in states:
		if state is Dictionary:
			state_names.append(str(state.get("name", "")))
	var description := str(entry.get("name", "")) + "\n" + str(entry.get("id", ""))
	description += "\nCategoría: " + str(entry.get("category", "Bloques"))
	if not state_names.is_empty():
		description += "\nPropiedades: " + ", ".join(state_names)
	description += "\nEstados registrados: " + str(entry.get("min_state_id", "?")) + "–" + str(entry.get("max_state_id", "?"))
	return description

func _on_catalog_item_selected(index: int) -> void:
	if index < 0 or index >= visible_catalog.size():
		return
	var entry: Dictionary = visible_catalog[index]
	selected_block_id = str(entry.get("id", "minecraft:stone"))
	selected_block_name = str(entry.get("name", selected_block_id))
	_update_selected_block_label()
	_set_status("Bloque seleccionado: " + selected_block_id + ". Haz clic en el mundo para colocarlo.")

func _update_selected_block_label() -> void:
	if selected_block_label != null:
		selected_block_label.text = selected_block_name + "  ·  " + selected_block_id

func _set_tool(tool_name: String) -> void:
	current_tool = tool_name
	for key in toolbar_buttons:
		var button: Button = toolbar_buttons[key]
		button.button_pressed = (str(key) == tool_name)
	_set_status("Herramienta activa: " + tool_name)

func _set_status(message: String) -> void:
	if tool_status_label == null:
		return
	tool_status_label.text = message
	tool_status_label.tooltip_text = message

func _position_text(position: Vector3i) -> String:
	return "(%d, %d, %d)" % [position.x, position.y, position.z]

func _unhandled_key_input(event: InputEvent) -> void:
	if not (event is InputEventKey):
		return
	var key_event := event as InputEventKey
	if not key_event.pressed or key_event.echo:
		return
	var focused_control := get_viewport().gui_get_focus_owner()
	if focused_control is LineEdit:
		return
	match key_event.keycode:
		KEY_V:
			_set_tool("select")
		KEY_B:
			_set_tool("place")
		KEY_X:
			_set_tool("erase")
		KEY_ESCAPE:
			selected_grid_pos = null
			_set_tool("select")
