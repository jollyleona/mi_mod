extends Control

const CATALOG_PATH := "res://data/blocks_1_21_1.json"
const TEXTURE_MAP_PATH := "res://data/block_texture_map.json"
const APP_VERSION := "0.8.23"
const MINECRAFT_VERSION := "1.21.1"
const MINECRAFT_DATA_VERSION := 3955
const AIR_IDS := ["minecraft:air", "minecraft:cave_air", "minecraft:void_air"]
const TemplateStoreScript = preload("res://scripts/template_store.gd")
const NBTReaderScript = preload("res://scripts/nbt_reader.gd")

var block_catalog: Array = []
var visible_catalog: Array = []
var icon_cache: Dictionary = {}
var block_texture_map: Dictionary = {}
var minecraft_asset_objects: Dictionary = {}
var texture_image_cache: Dictionary = {}
var minecraft_assets_root := ""
var selected_block_id := "minecraft:stone"
var selected_block_name := "Stone"
var selected_slab_half := "bottom"
var current_tool := "place"
# Y is stored in half-block units. X/Z remain whole-block coordinates.
var placed_blocks: Dictionary = {} # Vector3i -> {id, properties}
var block_nodes: Dictionary = {}
var selected_blocks: Dictionary = {}
var selected_grid_pos: Variant = null
var clipboard_blocks: Array = []
var clipboard_valid := false
var undo_stack: Array = []
var redo_stack: Array = []
var history_before: Dictionary = {}
var history_active := false
var mouse_painting := false
var paint_last_cell: Variant = null
var painted_mirror_cells: Dictionary = {}
var paint_layer_y := 0
var mass_place_dragging := false
var mass_place_start := Vector3i.ZERO
var mass_place_end := Vector3i.ZERO
var mass_place_preview: Node3D
var mass_place_dialog: Window
var mass_place_height := 3
var mass_place_mode := "walls"
var door_drag_start: Dictionary = {}
var room_doors: Array = []
var door_drag_preview: Array[Vector3i] = []
var door_nodes: Array = []

var world_viewport: SubViewport
var viewport_container: SubViewportContainer
var root_layout: BoxContainer
var center_panel: VBoxContainer
var catalog_panel: PanelContainer
var catalog_column: VBoxContainer
var catalog_controls: BoxContainer
var catalog_hint: Label
var catalog_dock_button: Button
var catalog_previous_button: Button
var catalog_next_button: Button
var catalog_dock_position := "right"
var editor_margin: MarginContainer
var mobile_camera_controls: HBoxContainer
var tool_panel_container: PanelContainer
var tool_scroll_container: ScrollContainer
var options_scroll_container: ScrollContainer
var is_mobile_landscape := false
var world_root: Node3D
var camera: Camera3D
var block_list: ItemList
var search_field: LineEdit
var catalog_count_label: Label
var selected_block_label: Label
var selected_block_preview: TextureRect
var selected_block_detail: Label
var target_block_label: Label
var texture_status_label: Label
var status_label: Label
var toolbar_buttons: Dictionary = {}
var toolbar_drag_suppress_click := false
var brush_results_scroll: ScrollContainer
var brush_add_found_button: Button
var mirror_mode_value := 0
var mirror_axis_value := 0
var mirror_axes: Dictionary = {"X": false, "Y": false, "Z": false}
var base_linked := true
var stair_facing_value := "north"
var stair_half_value := "bottom"
var mirror_axis_buttons: Dictionary = {}
var mirror_axis_adjust_buttons: Dictionary = {}
var mirror_center_button: Button
var slab_half_group: ButtonGroup
var stair_facing_group: ButtonGroup
var stair_half_group: ButtonGroup
var slab_options_container: HBoxContainer
var stair_options_container: HBoxContainer
var selection_actions_container: HBoxContainer
var base_link_button: Button
var mirror_center_x: SpinBox
var mirror_center_z: SpinBox
var move_x_spin: SpinBox
var move_y_spin: SpinBox
var move_z_spin: SpinBox
var repeat_x_spin: SpinBox
var repeat_y_spin: SpinBox
var repeat_z_spin: SpinBox

var camera_target := Vector3(8.0, 0.0, 8.0)
var camera_yaw := deg_to_rad(38.0)
var camera_pitch := deg_to_rad(38.0)
var camera_distance := 27.0
var orbiting := false
var panning := false
var mirror_center := Vector2(8.0, 8.0)
var mirror_center_y := 0.0
var mirror_center_y_spin: SpinBox
var mirror_plane_nodes: Dictionary = {}
var selection_rect: Panel
var selection_dragging := false
var selection_drag_start := Vector2.ZERO
var selection_drag_end := Vector2.ZERO
var selection_drag_additive := false
var selection_gizmo: Node3D
var gizmo_dragging := false
var gizmo_drag_axis_index := -1
var gizmo_drag_start := Vector2.ZERO
var gizmo_drag_center := Vector3.ZERO
var gizmo_drag_original_selection: Dictionary = {}
var transform_mode := "extend"
var grid_spacing := 1.0
var base_width := 48.0
var base_length := 48.0
var grid_mesh_instance: MeshInstance3D
var base_width_spin: SpinBox
var base_length_spin: SpinBox
var template_store: Variant
var active_template_id := ""
var layer_names: Array[String] = ["Suelo", "Paredes", "Techo", "Decoración"]
var active_layer_name := "Decoración"
var layer_visibility: Dictionary = {"Suelo": true, "Paredes": true, "Techo": true, "Decoración": true}
var layer_window: Window
var active_project_path := ""
var active_project_name := ""
var touch_points: Dictionary = {}
var layers_selector: OptionButton
var floor_mesh_instance: MeshInstance3D
var floor_body: StaticBody3D
var floor_shape: CollisionShape3D
const BASE_CENTER := Vector2(8.0, 8.0)
var brush_window: Window
var brush_rows: VBoxContainer
var brush_preset_option: OptionButton
var brush_name_field: LineEdit
var brush_material_search: LineEdit
var brush_material_results: ItemList
var brush_search_timer: Timer
var gizmo_preview_added: Dictionary = {}
var brush_presets: Dictionary = {}
var active_brush: Array[Dictionary] = []
var brush_random := false
var interface_resize_enabled := true
var window_move_enabled := false
var catalog_is_floating := false
var catalog_drag_active := false
var catalog_edge_resize_active := false
var catalog_edge_move_active := false
var catalog_edge_anchor := Vector2.ZERO
var catalog_edge_start_size := Vector2.ZERO
var catalog_drag_offset := Vector2.ZERO
var catalog_resize_active := false
var tool_resize_active := false
var interface_resize_button: Button
var catalog_anchor_button: Button
var selection_outline_instance: MeshInstance3D

func _ready() -> void:
	if OS.get_name() == "Windows":
		get_window().content_scale_factor = 0.88
	template_store = TemplateStoreScript.new()
	template_store.ensure_defaults()
	resized.connect(_on_editor_resized)
	get_viewport().size_changed.connect(_on_editor_resized)
	_load_catalog()
	_load_texture_map()
	_build_interface()
	_build_world()
	_refresh_catalog()
	_set_tool("place")
	_update_camera()
	_update_selected_block_label()
	if get_tree().root.has_meta("active_project_path"):
		active_project_path = str(get_tree().root.get_meta("active_project_path"))
		active_project_name = str(get_tree().root.get_meta("active_project_name", "Proyecto"))
		if FileAccess.file_exists(active_project_path):
			_load_room_from_path(active_project_path)
	_set_status("Listo. Toca para construir; pellizca para zoom y arrastra con dos dedos para girar.")
	set_process(not OS.has_feature("mobile"))
	call_deferred("_on_editor_resized")

func _load_catalog() -> void:
	if not FileAccess.file_exists(CATALOG_PATH):
		push_error("No se encontró el catálogo de bloques: " + CATALOG_PATH)
		return
	var parsed: Variant = JSON.parse_string(FileAccess.get_file_as_string(CATALOG_PATH))
	if parsed is Dictionary and parsed.get("blocks", []) is Array:
		block_catalog = parsed.get("blocks", []).duplicate(true)
		var has_mod_ore := false
		for entry in block_catalog:
			if str(entry.get("id", "")) == "mi_mod:mine_ore_marker":
				has_mod_ore = true
				break
		if not has_mod_ore:
			block_catalog.append({
				"id": "mi_mod:mine_ore_marker",
				"name": "Mena Tier I",
				"registry_name": "mine_ore_marker",
				"category": "Mi Mod",
				"default_state_id": 0,
				"min_state_id": 0,
				"max_state_id": 0,
				"bounding_box": "block",
				"states": []
			})
	else:
		push_error("El catálogo de bloques no tiene un formato válido.")

func _load_texture_map() -> void:
	if not FileAccess.file_exists(TEXTURE_MAP_PATH):
		push_warning("No se encontró el mapa de texturas de Minecraft.")
		return
	var parsed: Variant = JSON.parse_string(FileAccess.get_file_as_string(TEXTURE_MAP_PATH))
	if parsed is Dictionary:
		block_texture_map = parsed
	_auto_find_minecraft_assets()

func _auto_find_minecraft_assets() -> void:
	var candidates: Array[String] = []
	var appdata := OS.get_environment("APPDATA")
	if not appdata.is_empty():
		candidates.append(appdata.path_join(".minecraft").path_join("assets"))
	var home := OS.get_environment("HOME")
	if not home.is_empty():
		candidates.append(home.path_join(".minecraft").path_join("assets"))
	for candidate in candidates:
		if DirAccess.dir_exists_absolute(candidate):
			_set_minecraft_assets_root(candidate)
			if not minecraft_asset_objects.is_empty():
				return

func _set_minecraft_assets_root(path: String) -> void:
	minecraft_assets_root = path
	minecraft_asset_objects.clear()
	texture_image_cache.clear()
	var index_path := path.path_join("indexes")
	var dir := DirAccess.open(index_path)
	if dir == null:
		_update_texture_status()
		return
	var files: Array[String] = []
	dir.list_dir_begin()
	var file_name := dir.get_next()
	while not file_name.is_empty():
		if not dir.current_is_dir() and file_name.ends_with(".json"):
			files.append(file_name)
		file_name = dir.get_next()
	dir.list_dir_end()
	files.sort()
	files.reverse()
	for index_file in files:
		var parsed: Variant = JSON.parse_string(FileAccess.get_file_as_string(index_path.path_join(index_file)))
		if not (parsed is Dictionary):
			continue
		var objects: Variant = parsed.get("objects", {})
		if not (objects is Dictionary):
			continue
		for object_path in objects.keys():
			var key := str(object_path)
			if key.begins_with("minecraft/textures/block/") and key.ends_with(".png"):
				var record: Dictionary = objects[object_path]
				minecraft_asset_objects[key] = str(record.get("hash", ""))
		if not minecraft_asset_objects.is_empty():
			break
	icon_cache.clear()
	for key in block_nodes.keys():
		var body: StaticBody3D = block_nodes[key]
		var mesh_node := body.get_node_or_null("MeshInstance3D") as MeshInstance3D
		if mesh_node != null:
			mesh_node.material_override = _material_for_block(str(placed_blocks[key].get("id", "minecraft:stone")), selected_blocks.has(key))
	_refresh_catalog()
	_update_texture_status()

func _update_texture_status() -> void:
	if texture_status_label == null:
		return
	if FileAccess.file_exists("res://data/minecraft_textures/stone.png"):
		texture_status_label.text = "Texturas originales de Minecraft integradas en la aplicación"
	elif minecraft_asset_objects.is_empty():
		texture_status_label.text = "Texturas no detectadas · pulsa «Texturas» para elegir assets"
	else:
		texture_status_label.text = "Texturas de Minecraft localizadas · %d referencias disponibles" % minecraft_asset_objects.size()

func _open_texture_directory_dialog() -> void:
	var dialog := FileDialog.new()
	dialog.file_mode = FileDialog.FILE_MODE_OPEN_DIR
	dialog.access = FileDialog.ACCESS_FILESYSTEM
	dialog.title = "Selecciona la carpeta assets de Minecraft"
	dialog.dir_selected.connect(_set_minecraft_assets_root)
	add_child(dialog)
	dialog.popup_centered_ratio(0.8)

func _block_texture_path(block_id: String) -> String:
	var texture_name := str(block_texture_map.get(block_id, ""))
	if texture_name.is_empty() or minecraft_assets_root.is_empty():
		return ""
	var asset_key := "minecraft/textures/block/" + texture_name + ".png"
	var hash := str(minecraft_asset_objects.get(asset_key, ""))
	if hash.is_empty():
		return ""
	return minecraft_assets_root.path_join("objects").path_join(hash.substr(0, 2)).path_join(hash)

func _load_block_texture(block_id: String) -> Texture2D:
	var texture_name := str(block_texture_map.get(block_id, ""))
	if texture_name.is_empty():
		return null
	if texture_image_cache.has(texture_name):
		return texture_image_cache[texture_name] as Texture2D
	var texture: Texture2D = null
	var embedded_path := "res://data/minecraft_textures/" + texture_name + ".png"
	if ResourceLoader.exists(embedded_path):
		texture = load(embedded_path) as Texture2D
	if texture == null:
		var path := _block_texture_path(block_id)
		if not path.is_empty() and FileAccess.file_exists(path):
			var local_image := Image.new()
			if local_image.load(path) == OK and not local_image.is_empty():
				texture = ImageTexture.create_from_image(local_image)
	texture_image_cache[texture_name] = texture
	return texture

func _build_interface() -> void:
	var bg := ColorRect.new()
	bg.color = Color("#171a20")
	bg.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	bg.mouse_filter = Control.MOUSE_FILTER_IGNORE
	add_child(bg)

	var margin := MarginContainer.new()
	margin.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	for item in ["margin_left", "margin_top", "margin_right", "margin_bottom"]:
		margin.add_theme_constant_override(item, 6 if OS.has_feature("mobile") else 10)
	editor_margin = margin
	add_child(margin)

	var is_mobile := OS.has_feature("mobile")
	var layout := BoxContainer.new()
	layout.vertical = is_mobile
	root_layout = layout
	layout.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	layout.size_flags_vertical = Control.SIZE_EXPAND_FILL
	layout.add_theme_constant_override("separation", 8 if is_mobile else 10)
	margin.add_child(layout)

	var center := VBoxContainer.new()
	center_panel = center
	center.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	center.size_flags_vertical = Control.SIZE_EXPAND_FILL
	center.add_theme_constant_override("separation", 7)
	layout.add_child(center)

	var header := HBoxContainer.new()
	header.custom_minimum_size = Vector2(0, 40)
	header.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	if is_mobile:
		var header_scroll := ScrollContainer.new()
		header_scroll.horizontal_scroll_mode = ScrollContainer.SCROLL_MODE_AUTO
		header_scroll.vertical_scroll_mode = ScrollContainer.SCROLL_MODE_DISABLED
		header_scroll.size_flags_horizontal = Control.SIZE_EXPAND_FILL
		header_scroll.add_child(header)
		center.add_child(header_scroll)
	else:
		center.add_child(header)
	var spacer := Control.new()
	spacer.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	header.add_child(spacer)
	var undo_button := Button.new()
	undo_button.text = "↶"
	undo_button.tooltip_text = "Deshacer"
	undo_button.custom_minimum_size = Vector2(38, 36)
	undo_button.add_theme_font_size_override("font_size", 22)
	undo_button.pressed.connect(_undo)
	header.add_child(undo_button)
	var redo_button := Button.new()
	redo_button.text = "↷"
	redo_button.tooltip_text = "Rehacer"
	redo_button.custom_minimum_size = Vector2(38, 36)
	redo_button.add_theme_font_size_override("font_size", 22)
	redo_button.pressed.connect(_redo)
	header.add_child(redo_button)
	interface_resize_button = Button.new()
	interface_resize_button.text = "Editar"
	interface_resize_button.tooltip_text = "Activar o desactivar el redimensionado de las interfaces desde sus bordes"
	interface_resize_button.toggle_mode = true
	interface_resize_button.button_pressed = interface_resize_enabled
	interface_resize_button.pressed.connect(_toggle_interface_resize)
	header.add_child(interface_resize_button)
	_add_header_button(header, "Inicio", _go_home)
	var file_menu_button := MenuButton.new()
	file_menu_button.text = "Archivo"
	file_menu_button.custom_minimum_size = Vector2(92, 36)
	var file_menu := file_menu_button.get_popup()
	file_menu.add_item("Nuevo", 0)
	file_menu.add_item("Abrir", 1)
	file_menu.add_item("Guardar", 2)
	file_menu.add_separator()
	file_menu.add_item("Importar NBT", 3)
	file_menu.add_item("Exportar NBT", 4)
	file_menu.id_pressed.connect(_on_file_menu_action)
	header.add_child(file_menu_button)
	_add_header_button(header, "Capas", _open_layer_manager)
	_add_header_button(header, "Plantillas", _open_template_manager)

	viewport_container = SubViewportContainer.new()
	viewport_container.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	viewport_container.size_flags_vertical = Control.SIZE_EXPAND_FILL
	viewport_container.custom_minimum_size = Vector2(0, 220) if is_mobile else Vector2(0, 310)
	# El SubViewport se escala al rectángulo real del teléfono; nunca conserva
	# una resolución fija que pueda sobresalir del contenedor en horizontal.
	viewport_container.stretch = true
	viewport_container.mouse_filter = Control.MOUSE_FILTER_STOP
	viewport_container.gui_input.connect(_on_viewport_gui_input)
	center.add_child(viewport_container)
	if is_mobile:
		_add_mobile_camera_controls(center)
	selection_rect = Panel.new()
	selection_rect.visible = false
	selection_rect.mouse_filter = Control.MOUSE_FILTER_IGNORE
	selection_rect.z_index = 100
	var selection_style := StyleBoxFlat.new()
	selection_style.bg_color = Color(0.18, 0.52, 0.95, 0.18)
	selection_style.border_color = Color("#65baff")
	selection_style.set_border_width_all(2)
	selection_rect.add_theme_stylebox_override("panel", selection_style)
	add_child(selection_rect)

	world_viewport = SubViewport.new()
	world_viewport.size = Vector2i(960, 540) if OS.has_feature("mobile") else Vector2i(1280, 720)
	world_viewport.render_target_update_mode = SubViewport.UPDATE_WHEN_VISIBLE
	world_viewport.handle_input_locally = false
	viewport_container.add_child(world_viewport)

	var toolbar_panel := PanelContainer.new()
	tool_panel_container = toolbar_panel
	toolbar_panel.custom_minimum_size = Vector2(0, 142) if is_mobile else Vector2(0, 112)
	toolbar_panel.add_theme_stylebox_override("panel", _panel_style("#222832", 10))
	center.add_child(toolbar_panel)
	var tool_column := VBoxContainer.new()
	tool_column.add_theme_constant_override("separation", 3)
	toolbar_panel.add_child(tool_column)

	var tool_scroll := ScrollContainer.new()
	tool_scroll_container = tool_scroll
	tool_scroll.horizontal_scroll_mode = ScrollContainer.SCROLL_MODE_SHOW_NEVER
	tool_scroll.vertical_scroll_mode = ScrollContainer.SCROLL_MODE_DISABLED
	tool_scroll.custom_minimum_size = Vector2(0, 36)
	tool_column.add_child(tool_scroll)
	var toolbar := HBoxContainer.new()
	toolbar.name = "ToolButtonStrip"
	toolbar.add_theme_constant_override("separation", 6)
	tool_scroll.add_child(toolbar)
	_add_tool_button(toolbar, "Seleccionar [V]", "select")
	_add_tool_button(toolbar, "Colocar [B]", "place")
	_add_tool_button(toolbar, "Masa [M]", "mass_place")
	_add_tool_button(toolbar, "Eliminar [X]", "erase")
	_add_tool_button(toolbar, "Sustituir [T]", "replace")
	_add_tool_button(toolbar, "Puerta [G]", "door")
	_add_action_button(toolbar, "Girar [R]", _rotate_selection)
	var brush_button := _add_action_button(toolbar, "Pincel", _open_brush_editor)
	brush_button.custom_minimum_size = Vector2(76, 38)
	for toolbar_child in toolbar.get_children():
		if toolbar_child is Button:
			_attach_toolbar_drag_handle(toolbar_child, tool_scroll)
	selection_actions_container = HBoxContainer.new()
	selection_actions_container.add_theme_constant_override("separation", 6)
	selection_actions_container.visible = false
	tool_column.add_child(selection_actions_container)
	var selection_label := Label.new()
	selection_label.text = "Selección:"
	selection_actions_container.add_child(selection_label)
	_add_action_button(selection_actions_container, "Reflejar X [H]", _reflect_selection_x)
	_add_action_button(selection_actions_container, "Reflejar Z [J]", _reflect_selection_z)

	var options_scroll := ScrollContainer.new()
	options_scroll_container = options_scroll
	options_scroll.horizontal_scroll_mode = ScrollContainer.SCROLL_MODE_AUTO
	options_scroll.vertical_scroll_mode = ScrollContainer.SCROLL_MODE_DISABLED
	options_scroll.custom_minimum_size = Vector2(0, 44)
	tool_column.add_child(options_scroll)
	var options := HBoxContainer.new()
	options.add_theme_constant_override("separation", 7)
	options_scroll.add_child(options)
	_add_small_label(options, "Espejo · mundo")
	for axis in ["X", "Y", "Z"]:
		var axis_button := Button.new()
		axis_button.text = axis
		axis_button.tooltip_text = "Espejo del eje %s en coordenadas mundiales; 0 es el origen global" % axis
		axis_button.toggle_mode = true
		axis_button.custom_minimum_size = Vector2(42, 34)
		axis_button.button_pressed = bool(mirror_axes.get(axis, false))
		axis_button.pressed.connect(_select_mirror_axis.bind(axis))
		options.add_child(axis_button)
		mirror_axis_buttons[axis] = axis_button
		var adjust_stack := VBoxContainer.new()
		adjust_stack.add_theme_constant_override("separation", 0)
		adjust_stack.custom_minimum_size = Vector2(30, 40)
		var plus_button := Button.new()
		plus_button.text = "+"
		plus_button.custom_minimum_size = Vector2(30, 20)
		plus_button.tooltip_text = "Desplazar el plano del eje %s en sentido positivo" % axis
		plus_button.pressed.connect(_adjust_mirror_axis.bind(axis, 1.0))
		adjust_stack.add_child(plus_button)
		var minus_button := Button.new()
		minus_button.text = "−"
		minus_button.custom_minimum_size = Vector2(30, 20)
		minus_button.tooltip_text = "Desplazar el plano del eje %s en sentido negativo" % axis
		minus_button.pressed.connect(_adjust_mirror_axis.bind(axis, -1.0))
		adjust_stack.add_child(minus_button)
		options.add_child(adjust_stack)
		mirror_axis_adjust_buttons[axis] = {"minus": minus_button, "plus": plus_button, "stack": adjust_stack}
		var axis_active := bool(mirror_axes.get(axis, false))
		adjust_stack.visible = axis_active
		minus_button.visible = axis_active
		plus_button.visible = axis_active
	mirror_center_button = Button.new()
	mirror_center_button.text = "Centrar"
	mirror_center_button.custom_minimum_size = Vector2(78, 40)
	mirror_center_button.tooltip_text = "Centrar los espejos X y Z en el centro exacto de la base, incluido el medio bloque si sus dimensiones son impares"
	mirror_center_button.pressed.connect(_center_mirrors)
	options.add_child(mirror_center_button)
	_add_small_label(options, "Base")
	base_width_spin = _make_spinbox(4, 256, 48, 1)
	base_width_spin.prefix = "X "
	base_width_spin.value_changed.connect(_on_base_width_changed)
	options.add_child(base_width_spin)
	base_length_spin = _make_spinbox(4, 256, 48, 1)
	base_length_spin.prefix = "Z "
	base_length_spin.value_changed.connect(_on_base_length_changed)
	options.add_child(base_length_spin)
	base_link_button = Button.new()
	base_link_button.text = "Cuadrada ✓"
	base_link_button.toggle_mode = true
	base_link_button.button_pressed = true
	base_link_button.custom_minimum_size = Vector2(94, 30)
	base_link_button.tooltip_text = "Vincular dimensiones para mantener una base cuadrada"
	base_link_button.pressed.connect(_toggle_base_link)
	options.add_child(base_link_button)
	slab_options_container = HBoxContainer.new()
	slab_options_container.add_theme_constant_override("separation", 4)
	options.add_child(slab_options_container)
	_add_small_label(slab_options_container, "Losa")
	slab_half_group = ButtonGroup.new()
	var slab_bottom_button := _add_choice_button(slab_options_container, "Inferior", slab_half_group, _on_slab_half_changed, 0)
	slab_bottom_button.button_pressed = true
	_add_choice_button(slab_options_container, "Superior", slab_half_group, _on_slab_half_changed, 1)
	stair_options_container = HBoxContainer.new()
	stair_options_container.add_theme_constant_override("separation", 4)
	options.add_child(stair_options_container)
	_add_small_label(stair_options_container, "Escalera")
	stair_facing_group = ButtonGroup.new()
	for choice in [{"label":"N","id":"north"},{"label":"E","id":"east"},{"label":"S","id":"south"},{"label":"O","id":"west"}]:
		var facing_button := _add_choice_button(stair_options_container, str(choice.label), stair_facing_group, _on_stair_facing_changed, str(choice.id))
		if str(choice.id) == stair_facing_value:
			facing_button.button_pressed = true
	stair_half_group = ButtonGroup.new()
	var stair_bottom_button := _add_choice_button(stair_options_container, "Inferior", stair_half_group, _on_stair_half_changed, "bottom")
	stair_bottom_button.button_pressed = true
	_add_choice_button(stair_options_container, "Superior", stair_half_group, _on_stair_half_changed, "top")
	slab_options_container.visible = false
	stair_options_container.visible = false

	# Kept as non-visible compatibility controls for scripted tests; transforms are now performed with the 3D gizmo.
	move_x_spin = _make_spinbox(-256, 256, 0, 1)
	move_y_spin = _make_spinbox(-128, 128, 0, 0.5)
	move_z_spin = _make_spinbox(-256, 256, 0, 1)
	repeat_x_spin = _make_spinbox(1, 16, 1, 1)
	repeat_y_spin = _make_spinbox(1, 16, 1, 1)
	repeat_z_spin = _make_spinbox(1, 16, 1, 1)

	var footer := HBoxContainer.new()
	tool_column.add_child(footer)
	selected_block_label = Label.new()
	selected_block_label.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	selected_block_label.add_theme_color_override("font_color", Color("#e8edf4"))
	selected_block_label.clip_text = true
	selected_block_label.text = "Bloque activo: " + selected_block_name
	footer.add_child(selected_block_label)
	target_block_label = Label.new()
	target_block_label.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	target_block_label.clip_text = true
	target_block_label.add_theme_color_override("font_color", Color("#b8c5d6"))
	target_block_label.text = "Cursor: —"
	footer.add_child(target_block_label)
	status_label = Label.new()
	status_label.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	status_label.horizontal_alignment = HORIZONTAL_ALIGNMENT_RIGHT
	status_label.add_theme_color_override("font_color", Color("#aeb6c2"))
	status_label.add_theme_font_size_override("font_size", 11)
	status_label.clip_text = true
	footer.add_child(status_label)

	catalog_panel = PanelContainer.new()
	catalog_panel.custom_minimum_size = Vector2(0, 240) if is_mobile else Vector2(300, 0)
	catalog_panel.size_flags_horizontal = Control.SIZE_SHRINK_END
	catalog_panel.add_theme_stylebox_override("panel", _panel_style("#20252d", 10))
	if is_mobile:
		catalog_panel.size_flags_horizontal = Control.SIZE_EXPAND_FILL
		catalog_panel.size_flags_vertical = Control.SIZE_FILL
	else:
		catalog_panel.size_flags_horizontal = Control.SIZE_SHRINK_END
		catalog_panel.size_flags_vertical = Control.SIZE_EXPAND_FILL
	layout.add_child(catalog_panel)
	catalog_column = VBoxContainer.new()
	catalog_column.add_theme_constant_override("separation", 5)
	catalog_panel.add_child(catalog_column)
	var catalog_title_row := HBoxContainer.new()
	catalog_column.add_child(catalog_title_row)
	var catalog_title := Label.new()
	catalog_title.text = "BIBLIOTECA DE BLOQUES"
	catalog_title.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	catalog_title.add_theme_font_size_override("font_size", 15)
	catalog_title.add_theme_color_override("font_color", Color("#f1f3f5"))
	catalog_title_row.add_child(catalog_title)
	catalog_dock_button = Button.new()
	catalog_dock_button.text = "Arriba"
	catalog_dock_button.tooltip_text = "Anclar la biblioteca en la parte superior"
	catalog_dock_button.custom_minimum_size = Vector2(78, 30)
	catalog_dock_button.pressed.connect(_toggle_catalog_dock_position)
	catalog_title_row.add_child(catalog_dock_button)
	catalog_anchor_button = Button.new()
	catalog_anchor_button.text = "Desanclar"
	catalog_anchor_button.tooltip_text = "Desanclar la biblioteca para moverla libremente"
	catalog_anchor_button.custom_minimum_size = Vector2(94, 30)
	catalog_anchor_button.pressed.connect(_toggle_catalog_anchor)
	catalog_title_row.add_child(catalog_anchor_button)
	catalog_panel.gui_input.connect(_on_catalog_panel_edge_input)
	catalog_controls = BoxContainer.new()
	catalog_controls.vertical = true
	catalog_controls.add_theme_constant_override("separation", 6)
	catalog_column.add_child(catalog_controls)
	var selected_card := PanelContainer.new()
	selected_card.custom_minimum_size = Vector2(0, 48)
	selected_card.add_theme_stylebox_override("panel", _panel_style("#303b49", 8))
	catalog_controls.add_child(selected_card)
	var selected_row := HBoxContainer.new()
	selected_row.add_theme_constant_override("separation", 6)
	selected_card.add_child(selected_row)
	catalog_previous_button = Button.new()
	catalog_previous_button.text = "‹"
	catalog_previous_button.tooltip_text = "Bloque anterior (flecha arriba)"
	catalog_previous_button.custom_minimum_size = Vector2(32, 34)
	catalog_previous_button.add_theme_font_size_override("font_size", 22)
	catalog_previous_button.pressed.connect(_cycle_catalog_block.bind(-1))
	selected_row.add_child(catalog_previous_button)
	selected_block_preview = TextureRect.new()
	selected_block_preview.custom_minimum_size = Vector2(42, 42)
	selected_block_preview.expand_mode = TextureRect.EXPAND_FIT_WIDTH_PROPORTIONAL
	selected_block_preview.stretch_mode = TextureRect.STRETCH_KEEP_ASPECT_CENTERED
	selected_row.add_child(selected_block_preview)
	var selected_info := VBoxContainer.new()
	selected_info.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	selected_row.add_child(selected_info)
	var active_caption := Label.new()
	active_caption.text = "BLOQUE ACTIVO"
	active_caption.add_theme_font_size_override("font_size", 10)
	active_caption.add_theme_color_override("font_color", Color("#9eabbc"))
	selected_info.add_child(active_caption)
	selected_block_detail = Label.new()
	selected_block_detail.text = selected_block_name
	selected_block_detail.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	selected_block_detail.add_theme_font_size_override("font_size", 14)
	selected_block_detail.add_theme_color_override("font_color", Color("#ffffff"))
	selected_info.add_child(selected_block_detail)
	catalog_next_button = Button.new()
	catalog_next_button.text = "›"
	catalog_next_button.tooltip_text = "Bloque siguiente (flecha abajo)"
	catalog_next_button.custom_minimum_size = Vector2(32, 34)
	catalog_next_button.add_theme_font_size_override("font_size", 22)
	catalog_next_button.pressed.connect(_cycle_catalog_block.bind(1))
	selected_row.add_child(catalog_next_button)
	search_field = LineEdit.new()
	search_field.placeholder_text = "Buscar nombre o identificador..."
	search_field.clear_button_enabled = true
	search_field.custom_minimum_size = Vector2(0, 36)
	search_field.text_changed.connect(_on_search_changed)
	search_field.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	catalog_controls.add_child(search_field)
	catalog_count_label = Label.new()
	catalog_count_label.add_theme_font_size_override("font_size", 11)
	catalog_count_label.add_theme_color_override("font_color", Color("#aeb6c2"))
	catalog_controls.add_child(catalog_count_label)
	block_list = ItemList.new()
	block_list.size_flags_vertical = Control.SIZE_EXPAND_FILL
	block_list.icon_mode = ItemList.ICON_MODE_LEFT
	block_list.fixed_icon_size = Vector2i(34, 34)
	block_list.max_columns = 1
	block_list.max_text_lines = 2
	block_list.custom_minimum_size = Vector2(0, 120) if is_mobile else Vector2(0, 260)
	block_list.add_theme_constant_override("h_separation", 10)
	block_list.add_theme_constant_override("v_separation", 5)
	block_list.select_mode = ItemList.SELECT_SINGLE
	block_list.add_theme_font_size_override("font_size", 12)
	block_list.item_selected.connect(_on_catalog_item_selected)
	catalog_column.add_child(block_list)
	catalog_hint = Label.new()
	catalog_hint.text = "Catálogo de bloques de Minecraft Java 1.21.1."
	catalog_hint.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	catalog_hint.add_theme_font_size_override("font_size", 10)
	catalog_hint.add_theme_color_override("font_color", Color("#8793a2"))
	catalog_column.add_child(catalog_hint)
	catalog_panel.mouse_filter = Control.MOUSE_FILTER_STOP
	call_deferred("_on_editor_resized")

func _on_editor_resized() -> void:
	if root_layout == null:
		return
	var mobile := OS.has_feature("mobile")
	var viewport_size := get_viewport_rect().size
	if size.x > 1.0 and size.y > 1.0:
		viewport_size = size
	_set_responsive_layout(mobile, mobile and viewport_size.x > viewport_size.y)
	call_deferred("_sync_subviewport_size")

func _set_responsive_layout(mobile: bool, landscape: bool) -> void:
	if root_layout == null or center_panel == null or catalog_panel == null:
		return
	is_mobile_landscape = mobile and landscape
	if editor_margin != null:
		var margin_value := 4 if mobile else 10
		for item in ["margin_left", "margin_top", "margin_right", "margin_bottom"]:
			editor_margin.add_theme_constant_override(item, margin_value)

	center_panel.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	center_panel.size_flags_vertical = Control.SIZE_EXPAND_FILL
	viewport_container.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	viewport_container.size_flags_vertical = Control.SIZE_EXPAND_FILL
	block_list.size_flags_vertical = Control.SIZE_EXPAND_FILL

	var docked_at_top := catalog_dock_position == "top" and not catalog_is_floating
	if docked_at_top:
		# The catalog becomes a compact horizontal shelf above the 3D workspace.
		root_layout.vertical = true
		root_layout.move_child(catalog_panel, 0)
		root_layout.move_child(center_panel, 1)
		catalog_panel.custom_minimum_size = Vector2(0, 174 if not mobile else 158)
		catalog_panel.size_flags_horizontal = Control.SIZE_EXPAND_FILL
		catalog_panel.size_flags_vertical = Control.SIZE_SHRINK_BEGIN
		catalog_controls.vertical = false
		catalog_controls.size_flags_horizontal = Control.SIZE_EXPAND_FILL
		selected_block_preview.custom_minimum_size = Vector2(32, 32)
		search_field.custom_minimum_size = Vector2(190 if not mobile else 120, 34)
		catalog_count_label.custom_minimum_size = Vector2(90, 0)
		block_list.icon_mode = ItemList.ICON_MODE_TOP
		block_list.fixed_icon_size = Vector2i(28, 28)
		block_list.max_columns = clampi(int(maxf(1.0, size.x) / 76.0), 4, 18)
		block_list.max_text_lines = 1
		block_list.custom_minimum_size = Vector2(0, 76)
		block_list.size_flags_vertical = Control.SIZE_FILL
		if catalog_hint != null:
			catalog_hint.visible = false
		if texture_status_label != null:
			texture_status_label.visible = false
		tool_panel_container.custom_minimum_size = Vector2(0, 108 if mobile else 120)
		tool_scroll_container.custom_minimum_size = Vector2(0, 35 if mobile else 36)
		options_scroll_container.custom_minimum_size = Vector2(0, 44)
		if mobile_camera_controls != null:
			mobile_camera_controls.custom_minimum_size = Vector2(0, 32 if not landscape else 30)
		if center_panel.get_child_count() > 0 and center_panel.get_child(0) is ScrollContainer:
			(center_panel.get_child(0) as ScrollContainer).custom_minimum_size = Vector2(0, 30 if landscape else 32)
		root_layout.queue_sort()
		call_deferred("_sync_subviewport_size")
		return

	root_layout.vertical = mobile and not landscape
	if not catalog_is_floating:
		root_layout.move_child(center_panel, 0)
		root_layout.move_child(catalog_panel, 1)
	catalog_controls.vertical = true
	catalog_controls.size_flags_horizontal = Control.SIZE_FILL
	block_list.icon_mode = ItemList.ICON_MODE_LEFT
	block_list.fixed_icon_size = Vector2i(34, 34)
	block_list.max_columns = 1
	block_list.max_text_lines = 2

	if mobile and landscape:
		var screen_width := maxf(1.0, size.x)
		var side_width := clampf(screen_width * 0.30, 176.0, 236.0)
		catalog_panel.custom_minimum_size = Vector2(side_width, 0)
		catalog_panel.size_flags_horizontal = Control.SIZE_FILL
		catalog_panel.size_flags_vertical = Control.SIZE_EXPAND_FILL
		viewport_container.custom_minimum_size = Vector2(1, 1)
		block_list.custom_minimum_size = Vector2(0, 72)
		if catalog_hint != null:
			catalog_hint.visible = false
		if texture_status_label != null:
			texture_status_label.visible = false
		selected_block_preview.custom_minimum_size = Vector2(36, 36)
		tool_panel_container.custom_minimum_size = Vector2(0, 108)
		tool_scroll_container.custom_minimum_size = Vector2(0, 32)
		options_scroll_container.custom_minimum_size = Vector2(0, 44)
		if mobile_camera_controls != null:
			mobile_camera_controls.custom_minimum_size = Vector2(0, 30)
		if center_panel.get_child_count() > 0 and center_panel.get_child(0) is ScrollContainer:
			(center_panel.get_child(0) as ScrollContainer).custom_minimum_size = Vector2(0, 30)
	elif mobile:
		var screen_height := maxf(1.0, size.y)
		var library_height := clampf(screen_height * 0.27, 180.0, 250.0)
		catalog_panel.custom_minimum_size = Vector2(0, library_height)
		catalog_panel.size_flags_horizontal = Control.SIZE_EXPAND_FILL
		catalog_panel.size_flags_vertical = Control.SIZE_FILL
		viewport_container.custom_minimum_size = Vector2(0, clampf(screen_height * 0.25, 160.0, 250.0))
		block_list.custom_minimum_size = Vector2(0, maxf(64.0, library_height - 128.0))
		if catalog_hint != null:
			catalog_hint.visible = false
		if texture_status_label != null:
			texture_status_label.visible = false
		selected_block_preview.custom_minimum_size = Vector2(38, 38)
		tool_panel_container.custom_minimum_size = Vector2(0, 112)
		tool_scroll_container.custom_minimum_size = Vector2(0, 35)
		options_scroll_container.custom_minimum_size = Vector2(0, 44)
		if mobile_camera_controls != null:
			mobile_camera_controls.custom_minimum_size = Vector2(0, 32)
		if center_panel.get_child_count() > 0 and center_panel.get_child(0) is ScrollContainer:
			(center_panel.get_child(0) as ScrollContainer).custom_minimum_size = Vector2(0, 32)
	else:
		catalog_panel.custom_minimum_size = Vector2(300, 0)
		catalog_panel.size_flags_horizontal = Control.SIZE_SHRINK_END
		catalog_panel.size_flags_vertical = Control.SIZE_EXPAND_FILL
		viewport_container.custom_minimum_size = Vector2(0, 400)
		block_list.custom_minimum_size = Vector2(0, 300)
		if catalog_hint != null:
			catalog_hint.visible = true
		if texture_status_label != null:
			texture_status_label.visible = true
		selected_block_preview.custom_minimum_size = Vector2(42, 42)
		tool_panel_container.custom_minimum_size = Vector2(0, 120)
		tool_scroll_container.custom_minimum_size = Vector2(0, 36)
		options_scroll_container.custom_minimum_size = Vector2(0, 44)
		if mobile_camera_controls != null:
			mobile_camera_controls.custom_minimum_size = Vector2(0, 40)
	root_layout.queue_sort()
	call_deferred("_sync_subviewport_size")

func _sync_subviewport_size() -> void:
	if world_viewport == null or viewport_container == null:
		return
	var target_size := viewport_container.size
	if target_size.x <= 1.0 or target_size.y <= 1.0:
		return
	# Con stretch=true el SubViewport y el contenedor comparten exactamente
	# el mismo rectángulo, incluso en teléfonos estrechos o con barras del sistema.
	world_viewport.size = Vector2i(maxi(1, roundi(target_size.x)), maxi(1, roundi(target_size.y)))

func _on_file_menu_action(id: int) -> void:
	match id:
		0: _new_room()
		1: _open_room_dialog()
		2: _save_room_dialog()
		3: _import_nbt_dialog()
		4: _export_nbt_dialog()

func _go_home() -> void:
	var confirmation := ConfirmationDialog.new()
	confirmation.title = "Volver al inicio"
	confirmation.dialog_text = "Se cerrará el editor actual. Guarda tu habitación antes de continuar si todavía no lo has hecho."
	confirmation.ok_button_text = "Volver al inicio"
	confirmation.confirmed.connect(func() -> void:
		get_tree().change_scene_to_file("res://scenes/main_menu.tscn")
	)
	add_child(confirmation)
	confirmation.popup_centered(Vector2i(460, 180))

func _add_mobile_camera_controls(parent: VBoxContainer) -> void:
	var controls := HBoxContainer.new()
	mobile_camera_controls = controls
	controls.alignment = BoxContainer.ALIGNMENT_CENTER
	controls.add_theme_constant_override("separation", 8)
	parent.add_child(controls)
	_add_camera_button(controls, "↶", func() -> void: _mobile_camera_nudge(-0.18, 0.0))
	_add_camera_button(controls, "↑", func() -> void: _mobile_camera_nudge(0.0, 0.10))
	_add_camera_button(controls, "↓", func() -> void: _mobile_camera_nudge(0.0, -0.10))
	_add_camera_button(controls, "↷", func() -> void: _mobile_camera_nudge(0.18, 0.0))
	_add_camera_button(controls, "−", func() -> void: _mobile_camera_zoom(1.15))
	_add_camera_button(controls, "+", func() -> void: _mobile_camera_zoom(0.87))

func _add_camera_button(parent: HBoxContainer, label_text: String, callback: Callable) -> void:
	var button := Button.new()
	button.text = label_text
	button.custom_minimum_size = Vector2(48, 34) if OS.has_feature("mobile") else Vector2(44, 38)
	button.add_theme_font_size_override("font_size", 19)
	button.pressed.connect(callback)
	parent.add_child(button)

func _mobile_camera_nudge(yaw_delta: float, pitch_delta: float) -> void:
	camera_yaw += yaw_delta
	camera_pitch = clampf(camera_pitch + pitch_delta, deg_to_rad(12.0), deg_to_rad(82.0))
	_update_camera()

func _mobile_camera_zoom(factor: float) -> void:
	camera_distance = clampf(camera_distance * factor, 4.0, 70.0)
	_update_camera()

func _add_header_button(parent: HBoxContainer, text_value: String, callback: Callable) -> void:
	var button := Button.new()
	button.text = text_value
	button.custom_minimum_size = Vector2(68, 34) if OS.has_feature("mobile") else Vector2(82, 40)
	button.pressed.connect(callback)
	parent.add_child(button)

func _add_choice_button(parent: Node, text_value: String, group: ButtonGroup, callback: Callable, value: Variant) -> Button:
	var button := Button.new()
	button.text = text_value
	button.toggle_mode = true
	button.button_group = group
	button.custom_minimum_size = Vector2(56, 40)
	button.add_theme_font_size_override("font_size", 11)
	button.pressed.connect(callback.bind(value))
	parent.add_child(button)
	return button

func _on_stair_facing_changed(value: String) -> void:
	stair_facing_value = value

func _on_stair_half_changed(value: String) -> void:
	stair_half_value = value

func _refresh_block_property_controls() -> void:
	if slab_options_container != null:
		slab_options_container.visible = _is_slab(selected_block_id)
	if stair_options_container != null:
		stair_options_container.visible = _is_stairs(selected_block_id)

func _toggle_base_link() -> void:
	base_linked = not base_linked
	if base_link_button != null:
		base_link_button.button_pressed = base_linked
		base_link_button.text = "Cuadrada ✓" if base_linked else "Rectángulo"
	if base_linked:
		base_length = base_width
		_update_base_geometry()

func _add_small_label(parent: HBoxContainer, text_value: String) -> void:
	var label := Label.new()
	label.text = text_value
	label.add_theme_font_size_override("font_size", 10)
	label.add_theme_color_override("font_color", Color("#b5bfcb"))
	parent.add_child(label)

func _make_spinbox(minimum: float, maximum: float, initial: float, step_value: float) -> SpinBox:
	var spin := SpinBox.new()
	spin.min_value = minimum
	spin.max_value = maximum
	spin.value = initial
	spin.step = step_value
	spin.custom_minimum_size = Vector2(92, 38)
	spin.add_theme_constant_override("buttons_width", 30)
	var spin_line_edit := spin.get_line_edit()
	if spin_line_edit != null:
		spin_line_edit.select_all_on_focus = false
	return spin

func _panel_style(color_hex: String, radius: int) -> StyleBoxFlat:
	var style := StyleBoxFlat.new()
	style.bg_color = Color(color_hex)
	style.border_color = Color("#344253")
	style.set_border_width_all(3)
	style.corner_radius_top_left = radius
	style.corner_radius_top_right = radius
	style.corner_radius_bottom_left = radius
	style.corner_radius_bottom_right = radius
	style.content_margin_left = 10
	style.content_margin_right = 10
	style.content_margin_top = 8
	style.content_margin_bottom = 8
	return style

func _add_tool_button(parent: HBoxContainer, label_text: String, tool_name: String) -> void:
	var button := Button.new()
	button.text = label_text
	button.toggle_mode = true
	button.custom_minimum_size = Vector2(116, 44)
	button.pressed.connect(func() -> void:
		if parent.name == "ToolButtonStrip" and toolbar_drag_suppress_click:
			toolbar_drag_suppress_click = false
			return
		_set_tool(tool_name)
	)
	parent.add_child(button)
	toolbar_buttons[tool_name] = button

func _add_action_button(parent: Container, label_text: String, callback: Callable) -> Button:
	var button := Button.new()
	button.text = label_text
	button.custom_minimum_size = Vector2(110, 44)
	if parent.name == "ToolButtonStrip":
		button.pressed.connect(func() -> void:
			if toolbar_drag_suppress_click:
				toolbar_drag_suppress_click = false
				return
			callback.call()
		)
	else:
		button.pressed.connect(callback)
	parent.add_child(button)
	return button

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
	sun.shadow_enabled = not OS.has_feature("mobile")
	world_root.add_child(sun)
	camera = Camera3D.new()
	camera.current = true
	camera.fov = 52.0
	world_root.add_child(camera)
	_create_floor_and_grid()
	_create_mirror_plane()

func _create_floor_and_grid() -> void:
	floor_mesh_instance = MeshInstance3D.new()
	var plane := PlaneMesh.new()
	plane.size = Vector2(base_width, base_length)
	floor_mesh_instance.mesh = plane
	var initial_min_x := floorf(BASE_CENTER.x - base_width * 0.5)
	var initial_min_z := floorf(BASE_CENTER.y - base_length * 0.5)
	floor_mesh_instance.position = Vector3(initial_min_x + base_width * 0.5, -0.07, initial_min_z + base_length * 0.5)
	var floor_material := StandardMaterial3D.new()
	floor_material.albedo_color = Color("#8b929b")
	floor_material.roughness = 1.0
	floor_mesh_instance.material_override = floor_material
	world_root.add_child(floor_mesh_instance)
	floor_body = StaticBody3D.new()
	floor_body.name = "BuildFloor"
	floor_body.position = Vector3(initial_min_x + base_width * 0.5, -0.1, initial_min_z + base_length * 0.5)
	floor_shape = CollisionShape3D.new()
	var box_shape := BoxShape3D.new()
	box_shape.size = Vector3(base_width, 0.2, base_length)
	floor_shape.shape = box_shape
	floor_body.add_child(floor_shape)
	world_root.add_child(floor_body)
	grid_mesh_instance = MeshInstance3D.new()
	grid_mesh_instance.name = "EditableGrid"
	world_root.add_child(grid_mesh_instance)
	_rebuild_grid_mesh()

func _on_base_width_changed(value: float) -> void:
	base_width = clampf(roundf(value), 4.0, 256.0)
	if base_linked:
		base_length = base_width
	_update_base_geometry()

func _on_base_length_changed(value: float) -> void:
	base_length = clampf(roundf(value), 4.0, 256.0)
	if base_linked:
		base_width = base_length
	_update_base_geometry()

func _update_base_geometry() -> void:
	var min_x := floorf(BASE_CENTER.x - base_width * 0.5)
	var min_z := floorf(BASE_CENTER.y - base_length * 0.5)
	var aligned_center := Vector3(min_x + base_width * 0.5, 0.0, min_z + base_length * 0.5)
	if floor_mesh_instance != null:
		floor_mesh_instance.position = Vector3(aligned_center.x, -0.07, aligned_center.z)
	if floor_body != null:
		floor_body.position = Vector3(aligned_center.x, -0.1, aligned_center.z)
	if base_width_spin != null and not is_equal_approx(base_width_spin.value, base_width):
		base_width_spin.set_value_no_signal(base_width)
	if base_length_spin != null and not is_equal_approx(base_length_spin.value, base_length):
		base_length_spin.set_value_no_signal(base_length)
	if base_link_button != null:
		base_link_button.button_pressed = base_linked
		base_link_button.text = "Cuadrada ✓" if base_linked else "Rectángulo"
	if floor_mesh_instance != null and floor_mesh_instance.mesh is PlaneMesh:
		(floor_mesh_instance.mesh as PlaneMesh).size = Vector2(base_width, base_length)
	if floor_shape != null and floor_shape.shape is BoxShape3D:
		(floor_shape.shape as BoxShape3D).size = Vector3(base_width, 0.2, base_length)
	_rebuild_grid_mesh()
	_update_mirror_plane()
	_set_status("Base: %d × %d bloques." % [int(base_width), int(base_length)])

func _rebuild_grid_mesh() -> void:
	if grid_mesh_instance == null:
		return
	var grid_mesh := ImmediateMesh.new()
	var grid_material := StandardMaterial3D.new()
	grid_material.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	grid_material.albedo_color = Color(0.18, 0.21, 0.25, 0.72)
	grid_material.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA
	grid_mesh.surface_begin(Mesh.PRIMITIVE_LINES, grid_material)
	var min_x := floorf(BASE_CENTER.x - base_width * 0.5)
	var max_x := min_x + base_width
	var min_z := floorf(BASE_CENTER.y - base_length * 0.5)
	var max_z := min_z + base_length
	var steps_x := ceili(base_width / grid_spacing)
	var steps_z := ceili(base_length / grid_spacing)
	for i in range(steps_x + 1):
		var x := minf(min_x + float(i) * grid_spacing, max_x)
		grid_mesh.surface_add_vertex(Vector3(x, 0.006, min_z))
		grid_mesh.surface_add_vertex(Vector3(x, 0.006, max_z))
	for i in range(steps_z + 1):
		var z := minf(min_z + float(i) * grid_spacing, max_z)
		grid_mesh.surface_add_vertex(Vector3(min_x, 0.006, z))
		grid_mesh.surface_add_vertex(Vector3(max_x, 0.006, z))
	grid_mesh.surface_end()
	grid_mesh_instance.mesh = grid_mesh

func _process(delta: float) -> void:
	var focus := get_viewport().gui_get_focus_owner()
	if focus is LineEdit or focus is TextEdit or focus is SpinBox:
		return
	var forward := Vector3(-sin(camera_yaw), 0.0, -cos(camera_yaw))
	var right := Vector3(cos(camera_yaw), 0.0, -sin(camera_yaw))
	var movement := Vector3.ZERO
	if Input.is_key_pressed(KEY_W): movement += forward
	if Input.is_key_pressed(KEY_S): movement -= forward
	if Input.is_key_pressed(KEY_D): movement += right
	if Input.is_key_pressed(KEY_A): movement -= right
	if movement.length_squared() > 0.0:
		camera_target += movement.normalized() * maxf(4.0, camera_distance * 0.65) * delta
		_update_camera()

func _update_camera() -> void:
	if camera == null:
		return
	var direction := Vector3(sin(camera_yaw) * cos(camera_pitch), sin(camera_pitch), cos(camera_yaw) * cos(camera_pitch))
	camera.position = camera_target + direction * camera_distance
	camera.look_at(camera_target, Vector3.UP)

func _on_viewport_gui_input(event: InputEvent) -> void:
	if event is InputEventScreenTouch:
		var touch := event as InputEventScreenTouch
		if touch.pressed:
			touch_points[touch.index] = touch.position
			if touch_points.size() >= 2:
				mouse_painting = false
				orbiting = false
				panning = true
		else:
			touch_points.erase(touch.index)
			if touch_points.size() < 2:
				panning = false
			viewport_container.accept_event()
	elif event is InputEventScreenDrag:
		var drag := event as InputEventScreenDrag
		if touch_points.size() >= 2:
			var touch_ids: Array = touch_points.keys()
			var previous_a: Vector2 = touch_points[touch_ids[0]]
			var previous_b: Vector2 = touch_points[touch_ids[1]]
			var previous_distance := previous_a.distance_to(previous_b)
			touch_points[drag.index] = drag.position
			var current_a: Vector2 = touch_points[touch_ids[0]]
			var current_b: Vector2 = touch_points[touch_ids[1]]
			var current_distance := current_a.distance_to(current_b)
			if previous_distance > 1.0 and current_distance > 1.0:
				if absf(current_distance - previous_distance) > 1.5:
					camera_distance = clampf(camera_distance * previous_distance / current_distance, 4.0, 70.0)
				else:
					camera_yaw -= drag.relative.x * 0.009
					camera_pitch = clampf(camera_pitch + drag.relative.y * 0.009, deg_to_rad(12.0), deg_to_rad(82.0))
			_update_camera()
			viewport_container.accept_event()
	elif event is InputEventMagnifyGesture:
		var magnify := event as InputEventMagnifyGesture
		camera_distance = clampf(camera_distance / maxf(magnify.factor, 0.1), 4.0, 70.0)
		_update_camera()
		viewport_container.accept_event()
	elif event is InputEventPanGesture:
		var pan := event as InputEventPanGesture
		camera_target += (-camera.global_transform.basis.x * pan.delta.x + camera.global_transform.basis.y * pan.delta.y) * camera_distance * 0.0015
		_update_camera()
		viewport_container.accept_event()
	elif event is InputEventMouseButton:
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
		elif mouse_event.button_index == MOUSE_BUTTON_LEFT:
			if mouse_event.pressed:
				if current_tool == "select":
					var gizmo_axis := _hit_gizmo_axis(mouse_event.position)
					if gizmo_axis >= 0:
						_begin_gizmo_drag(gizmo_axis, mouse_event.position)
					else:
						selection_dragging = true
						selection_drag_start = mouse_event.position
						selection_drag_end = mouse_event.position
						selection_drag_additive = mouse_event.ctrl_pressed or mouse_event.shift_pressed
						_update_selection_rectangle()
				elif current_tool == "mass_place":
					var mass_hit := _raycast_world(mouse_event.position)
					if not mass_hit.is_empty():
						var mass_target := _target_position_from_hit(mass_hit.get("position", Vector3.ZERO), mass_hit.get("normal", Vector3.UP), _is_slab(selected_block_id))
						mass_place_start = mass_target
						mass_place_end = mass_target
						mass_place_dragging = true
						_begin_history_action()
						_update_mass_place_preview()
						_set_status("Colocación masiva: arrastra para definir el área.")
				elif current_tool == "door":
					_begin_history_action()
					_start_door_drag(mouse_event.position)
				elif current_tool == "replace" and not selected_blocks.is_empty():
					_begin_history_action()
					_replace_selection(selected_block_id)
					_commit_history_action()
				elif current_tool in ["place", "erase", "replace"]:
					_begin_history_action()
					mouse_painting = true
					paint_last_cell = null
					painted_mirror_cells.clear()
					_handle_world_click(mouse_event.position, mouse_event.ctrl_pressed, mouse_event.shift_pressed, false)
			else:
				if mass_place_dragging:
					mass_place_dragging = false
					_open_mass_place_options()
				elif selection_dragging:
					selection_dragging = false
					if selection_rect != null:
						selection_rect.visible = false
					if selection_drag_start.distance_to(selection_drag_end) >= 6.0:
						_select_blocks_in_screen_rect(selection_drag_start, selection_drag_end, selection_drag_additive)
					else:
						_handle_world_click(mouse_event.position, mouse_event.ctrl_pressed, mouse_event.shift_pressed, false)
				elif gizmo_dragging:
					gizmo_dragging = false
					_commit_history_action()
					gizmo_preview_added.clear()
				elif current_tool == "door" and not door_drag_start.is_empty():
					var end_hit := _raycast_world(mouse_event.position)
					if not end_hit.is_empty():
						_mark_dragged_door(door_drag_start, end_hit)
					door_drag_start.clear()
					door_drag_preview.clear()
					_refresh_selection_visuals()
				if mouse_painting:
					mouse_painting = false
					paint_last_cell = null
					painted_mirror_cells.clear()
				_commit_history_action()
			viewport_container.accept_event()
	elif event is InputEventMouseMotion:
		var motion := event as InputEventMouseMotion
		if orbiting:
			camera_yaw -= motion.relative.x * 0.009
			camera_pitch = clampf(camera_pitch + motion.relative.y * 0.009, deg_to_rad(12.0), deg_to_rad(82.0))
			_update_camera()
			viewport_container.accept_event()
		elif panning:
			camera_target += (-camera.global_transform.basis.x * motion.relative.x + camera.global_transform.basis.y * motion.relative.y) * camera_distance * 0.0015
			_update_camera()
			viewport_container.accept_event()
		elif mass_place_dragging and (motion.button_mask & MOUSE_BUTTON_MASK_LEFT) != 0:
			var mass_hit := _raycast_world(motion.position)
			if not mass_hit.is_empty():
				var mass_target := _target_position_from_hit(mass_hit.get("position", Vector3.ZERO), mass_hit.get("normal", Vector3.UP), _is_slab(selected_block_id))
				mass_place_end = Vector3i(mass_target.x, mass_place_start.y, mass_target.z)
				_update_mass_place_preview()
			viewport_container.accept_event()
		elif selection_dragging and (motion.button_mask & MOUSE_BUTTON_MASK_LEFT) != 0:
			selection_drag_end = motion.position
			_update_selection_rectangle()
			viewport_container.accept_event()
		elif gizmo_dragging and (motion.button_mask & MOUSE_BUTTON_MASK_LEFT) != 0:
			_update_gizmo_drag(motion.position)
			viewport_container.accept_event()
		elif mouse_painting and (motion.button_mask & MOUSE_BUTTON_MASK_LEFT) != 0:
			_handle_world_click(motion.position, false, false, true)
			viewport_container.accept_event()
		else:
			_update_hover_indicator(motion.position)
			if current_tool == "door" and not door_drag_start.is_empty():
				_update_door_drag_status(motion.position)

func _raycast_world(mouse_position: Vector2) -> Dictionary:
	if viewport_container == null or world_viewport == null or camera == null:
		return {}
	var size := viewport_container.size
	var scaled := Vector2(mouse_position.x * float(world_viewport.size.x) / maxf(size.x, 1.0), mouse_position.y * float(world_viewport.size.y) / maxf(size.y, 1.0))
	var origin := camera.project_ray_origin(scaled)
	var direction := camera.project_ray_normal(scaled)
	var query := PhysicsRayQueryParameters3D.create(origin, origin + direction * 250.0)
	var hit := camera.get_world_3d().direct_space_state.intersect_ray(query)
	if hit.is_empty():
		return {}
	var collider: Object = hit.get("collider")
	if collider is StaticBody3D and (collider as StaticBody3D).has_meta("grid_pos"):
		hit["grid_pos"] = (collider as StaticBody3D).get_meta("grid_pos")
	return hit

func _update_hover_indicator(mouse_position: Vector2) -> void:
	if target_block_label == null:
		return
	var hit := _raycast_world(mouse_position)
	if hit.is_empty():
		target_block_label.text = "Cursor: —"
		return
	var collider: Object = hit.get("collider")
	if collider is StaticBody3D and (collider as StaticBody3D).has_meta("block_id"):
		var block_id := str((collider as StaticBody3D).get_meta("block_id"))
		target_block_label.text = "Bajo cursor: " + block_id
	else:
		target_block_label.text = "Bajo cursor: suelo"

func _handle_world_click(mouse_position: Vector2, ctrl_pressed: bool = false, shift_pressed: bool = false, is_drag: bool = false) -> void:
	var hit := _raycast_world(mouse_position)
	if hit.is_empty():
		_update_hover_indicator(mouse_position)
		return
	var collider: Object = hit.get("collider")
	var is_block := collider is StaticBody3D and (collider as StaticBody3D).has_meta("grid_pos")
	var hit_pos: Vector3 = hit.get("position", Vector3.ZERO)
	var hit_normal: Vector3 = hit.get("normal", Vector3.UP)
	var existing := Vector3i.ZERO
	if is_block:
		existing = hit["grid_pos"]
	match current_tool:
		"erase":
			if is_block and (not is_drag or paint_last_cell != existing) and not _mirror_stroke_cell_processed(existing):
				var removed_count := _remove_block_with_mirror(existing)
				_mark_mirror_stroke_cells(existing)
				paint_last_cell = existing
				_set_status("Eliminados %d bloque(s), incluyendo sus copias en espejo." % removed_count)
		"select":
			if is_block:
				_select_block(existing, ctrl_pressed, shift_pressed)
			else:
				selected_blocks.clear()
				selected_grid_pos = null
				_refresh_selection_visuals()
				_set_status("Selección quitada.")
		"replace":
			if selected_blocks.is_empty() and is_block and (not is_drag or paint_last_cell != existing):
				_replace_block(existing, selected_block_id)
				paint_last_cell = existing
		"place":
			var target := _target_position_from_hit(hit_pos, hit_normal, _is_slab(selected_block_id))
			if mouse_painting:
				if not is_drag:
					paint_layer_y = target.y
				else:
					target.y = paint_layer_y
			if (not is_drag or paint_last_cell != target) and not _mirror_stroke_cell_processed(target):
				_place_block_with_mirror(target)
				_mark_mirror_stroke_cells(target)
			paint_last_cell = target
	_update_hover_indicator(mouse_position)

func _start_door_drag(mouse_position: Vector2) -> void:
	var hit := _raycast_world(mouse_position)
	if hit.is_empty() or not hit.has("grid_pos"):
		_set_status("La herramienta Puerta solo marca bloques que ya estén colocados.")
		return
	var hit_pos: Vector3 = hit.get("position", Vector3.ZERO)
	var pos := Vector3i(floori(hit_pos.x), maxi(0, floori(hit_pos.y)), floori(hit_pos.z))
	if hit.has("grid_pos"):
		var grid_pos: Vector3i = hit["grid_pos"]
		pos = Vector3i(grid_pos.x, floori(float(grid_pos.y) / 2.0), grid_pos.z)
	door_drag_start = {"pos": pos, "normal": hit.get("normal", Vector3.UP)}
	door_drag_preview.clear()
	_set_status("Puerta: arrastra sobre bloques existentes para marcarlos; no se crearán ni borrarán bloques.")

func _update_door_drag_status(mouse_position: Vector2) -> void:
	var hit := _raycast_world(mouse_position)
	if hit.is_empty() or not hit.has("grid_pos"):
		return
	door_drag_preview = _door_blocks_in_drag(door_drag_start, hit)
	selected_blocks.clear()
	for pos in door_drag_preview:
		selected_blocks[pos] = true
	_refresh_selection_visuals()
	_set_status("Marcando %d bloque(s) existentes como puerta · suelta para confirmar." % door_drag_preview.size())

func _door_blocks_in_drag(start_data: Dictionary, end_hit: Dictionary) -> Array[Vector3i]:
	var result: Array[Vector3i] = []
	if not end_hit.has("grid_pos"):
		return result
	var start_pos: Vector3i = start_data.get("pos", Vector3i.ZERO)
	var end_pos: Vector3i = end_hit.get("grid_pos", Vector3i.ZERO)
	var normal: Vector3 = start_data.get("normal", Vector3.UP)
	var along_x := absf(normal.z) >= absf(normal.x)
	var plane := start_pos.z if along_x else start_pos.x
	var min_axis := mini(start_pos.x if along_x else start_pos.z, end_pos.x if along_x else end_pos.z)
	var max_axis := maxi(start_pos.x if along_x else start_pos.z, end_pos.x if along_x else end_pos.z)
	var min_y := mini(start_pos.y, floori(float(end_pos.y) / 2.0))
	var max_y := maxi(start_pos.y, floori(float(end_pos.y) / 2.0))
	for key in placed_blocks.keys():
		var pos: Vector3i = key
		var record: Dictionary = placed_blocks[pos]
		if str(record.get("id", "minecraft:air")) in AIR_IDS:
			continue
		var same_plane := pos.z == plane if along_x else pos.x == plane
		var axis := pos.x if along_x else pos.z
		var block_y := floori(float(pos.y) / 2.0)
		if same_plane and axis >= min_axis and axis <= max_axis and block_y >= min_y and block_y <= max_y:
			result.append(pos)
	result.sort_custom(_sort_block_positions)
	return result

func _mark_dragged_door(start_data: Dictionary, end_hit: Dictionary) -> void:
	var marked := _door_blocks_in_drag(start_data, end_hit)
	if marked.is_empty():
		_set_status("No hay bloques colocados en el área arrastrada. No se ha modificado la habitación.")
		return
	var normal: Vector3 = start_data.get("normal", Vector3.UP)
	var along_x := absf(normal.z) >= absf(normal.x)
	var side := "north" if along_x and normal.z < 0.0 else "south" if along_x else "west" if normal.x < 0.0 else "east"
	var min_x := 2147483647
	var min_y := 2147483647
	var min_z := 2147483647
	var max_x := -2147483647
	var max_y := -2147483647
	var max_z := -2147483647
	var positions: Array = []
	for pos in marked:
		min_x = mini(min_x, pos.x); min_y = mini(min_y, floori(float(pos.y) / 2.0)); min_z = mini(min_z, pos.z)
		max_x = maxi(max_x, pos.x); max_y = maxi(max_y, floori(float(pos.y) / 2.0)); max_z = maxi(max_z, pos.z)
		positions.append([pos.x, pos.y, pos.z])
	var width := max_x - min_x + 1 if along_x else max_z - min_z + 1
	room_doors.append({"side": side, "pos": [min_x, min_y, min_z], "width": width, "height": max_y - min_y + 1, "blocks": positions})
	selected_blocks.clear()
	for pos in marked:
		selected_blocks[pos] = true
	selected_grid_pos = marked[0]
	_rebuild_door_markers()
	_refresh_selection_visuals()
	_set_status("Marcados %d bloques existentes como puerta (%s). No se han colocado ni eliminado bloques." % [marked.size(), side])

func _set_block_overwriting(pos: Vector3i, block_id: String, properties: Dictionary) -> void:
	var occupied: Variant = _find_block_in_cell(pos.x, floori(float(pos.y) / 2.0), pos.z)
	if occupied != null:
		_remove_block(occupied)
	_place_block(pos, block_id, properties)

func _target_position_from_hit(hit_pos: Vector3, normal: Vector3, is_slab: bool) -> Vector3i:
	var x := floori(hit_pos.x)
	var z := floori(hit_pos.z)
	var y_half := 0
	if normal.y > 0.5:
		y_half = roundi(hit_pos.y * 2.0) if is_slab else ceili(hit_pos.y - 0.0001) * 2
	elif normal.y < -0.5:
		y_half = maxi(0, (floori(hit_pos.y - 0.0001) - 1) * 2)
	else:
		var block_y := floori(hit_pos.y)
		if is_slab:
			y_half = block_y * 2 + (1 if hit_pos.y - float(block_y) >= 0.5 else 0)
		else:
			y_half = block_y * 2
	return Vector3i(x, y_half, z)

func _default_properties_for_selected() -> Dictionary:
	return _default_properties_for_block(selected_block_id)

func _default_properties_for_block(block_id: String) -> Dictionary:
	if _is_slab(block_id):
		return {"type": selected_slab_half, "waterlogged": "false"}
	if _is_stairs(block_id):
		return {"facing": stair_facing_value, "half": stair_half_value, "shape": "straight", "waterlogged": "false"}
	return {}

func _is_slab(block_id: String) -> bool:
	return block_id.ends_with("_slab")

func _is_stairs(block_id: String) -> bool:
	return block_id.ends_with("_stairs")

func _find_block_in_cell(x: int, y_block: int, z: int) -> Variant:
	for key in placed_blocks.keys():
		var pos: Vector3i = key
		if pos.x == x and pos.z == z and floori(float(pos.y) / 2.0) == y_block:
			return pos
	return null

func _is_inside_build_base(pos: Vector3i) -> bool:
	# Use the same integer-aligned origin as the visible floor and grid.
	var min_x := floorf(BASE_CENTER.x - base_width * 0.5)
	var max_x := min_x + base_width
	var min_z := floorf(BASE_CENTER.y - base_length * 0.5)
	var max_z := min_z + base_length
	return float(pos.x) >= min_x and float(pos.x + 1) <= max_x and float(pos.z) >= min_z and float(pos.z + 1) <= max_z

func _place_block(pos: Vector3i, block_id: String, properties: Dictionary = {}, refresh_selection: bool = true) -> bool:
	if pos.y < 0 or not _is_inside_build_base(pos):
		return false
	var y_block := floori(float(pos.y) / 2.0)
	var normalized := pos
	var props := properties.duplicate(true)
	if _is_slab(block_id):
		var slab_type := str(props.get("type", "bottom"))
		if slab_type not in ["bottom", "top", "double"]:
			slab_type = "bottom"
		props["type"] = slab_type
		normalized.y = y_block * 2 + (1 if slab_type == "top" else 0)
	else:
		normalized.y = y_block * 2

	var occupied: Variant = _find_block_in_cell(normalized.x, y_block, normalized.z)
	if occupied != null:
		var old_pos: Vector3i = occupied
		var old: Dictionary = placed_blocks[old_pos]
		var old_props: Dictionary = old.get("properties", {})
		var old_type := str(old_props.get("type", ""))
		var new_type := str(props.get("type", ""))
		if _is_slab(block_id) and str(old.get("id", "")) == block_id and old_type != new_type and old_type in ["bottom", "top"] and new_type in ["bottom", "top"]:
			_remove_block(old_pos)
			props["type"] = "double"
			return _add_block_visual(Vector3i(normalized.x, y_block * 2, normalized.z), block_id, props, refresh_selection)
		return false
	return _add_block_visual(normalized, block_id, props, refresh_selection)

func _add_block_visual(pos: Vector3i, block_id: String, properties: Dictionary, refresh_selection: bool = true, requested_layer: String = "") -> bool:
	if pos.y < 0 or not _is_inside_build_base(pos):
		return false
	var layer_name := requested_layer if not requested_layer.is_empty() else active_layer_name
	if not layer_names.has(layer_name):
		layer_names.append(layer_name)
		layer_visibility[layer_name] = true
	placed_blocks[pos] = {"id": block_id, "properties": properties.duplicate(true), "layer": layer_name}
	if block_id in AIR_IDS:
		if refresh_selection:
			_refresh_selection_visuals()
		return true
	var is_slab := _is_slab(block_id)
	var double_slab := is_slab and str(properties.get("type", "bottom")) == "double"
	var height := 1.0 if not is_slab or double_slab else 0.5
	var body := StaticBody3D.new()
	body.name = "Block_" + str(pos.x) + "_" + str(pos.y) + "_" + str(pos.z)
	body.position = Vector3(float(pos.x) + 0.5, float(pos.y) * 0.5 + height * 0.5, float(pos.z) + 0.5)
	body.set_meta("grid_pos", pos)
	body.set_meta("block_id", block_id)
	var shape_node := CollisionShape3D.new()
	var shape := BoxShape3D.new()
	shape.size = Vector3(1.0, height, 1.0)
	shape_node.shape = shape
	body.add_child(shape_node)
	var mesh_node := MeshInstance3D.new()
	mesh_node.name = "MeshInstance3D"
	var cube := BoxMesh.new()
	cube.size = Vector3(1.0, height, 1.0)
	mesh_node.mesh = cube
	var material := _material_for_block(block_id, false)
	mesh_node.material_override = material
	body.add_child(mesh_node)
	var layer_is_visible := bool(layer_visibility.get(layer_name, true))
	body.visible = layer_is_visible
	body.collision_layer = 1 if layer_is_visible else 0
	world_root.add_child(body)
	block_nodes[pos] = body
	if refresh_selection:
		_refresh_selection_visuals()
	return true

func _place_block_fast_empty(pos: Vector3i, block_id: String, properties: Dictionary) -> bool:
	if pos.y < 0 or not _is_inside_build_base(pos):
		return false
	var normalized := pos
	var props := properties.duplicate(true)
	var y_block := floori(float(pos.y) / 2.0)
	if _is_slab(block_id):
		var slab_type := str(props.get("type", "bottom"))
		if slab_type not in ["bottom", "top", "double"]:
			slab_type = "bottom"
		props["type"] = slab_type
		normalized.y = y_block * 2 + (1 if slab_type == "top" else 0)
	else:
		normalized.y = y_block * 2
	return _add_block_visual(normalized, block_id, props, false)

func _remove_block(pos: Vector3i) -> void:
	if not placed_blocks.has(pos):
		return
	if block_nodes.has(pos):
		var node: Node3D = block_nodes[pos]
		block_nodes.erase(pos)
		node.queue_free()
	placed_blocks.erase(pos)
	selected_blocks.erase(pos)
	if selected_grid_pos == pos:
		selected_grid_pos = null
	_refresh_selection_visuals()

func _remove_block_with_mirror(pos: Vector3i) -> int:
	var removed_count := 0
	for target in _mirror_positions(pos):
		if placed_blocks.has(target):
			_remove_block(target)
			removed_count += 1
	_refresh_selection_visuals()
	return removed_count

func _replace_selection(new_id: String) -> void:
	if selected_blocks.is_empty():
		return
	var positions: Array = selected_blocks.keys()
	var replacement_selection: Dictionary = {}
	for pos_variant in positions:
		var pos: Vector3i = pos_variant
		if not placed_blocks.has(pos):
			continue
		var old: Dictionary = placed_blocks[pos]
		var old_props: Dictionary = old.get("properties", {})
		var props: Dictionary = {}
		if _is_slab(new_id):
			var half := str(old_props.get("type", "bottom"))
			props = {"type": half if half in ["bottom", "top"] else "bottom", "waterlogged": "false"}
		_remove_block(pos)
		if _place_block(pos, new_id, props):
			replacement_selection[pos] = true
	selected_blocks = replacement_selection
	_refresh_selection_visuals()
	_set_status("Sustituidos %d bloque(s) por %s." % [replacement_selection.size(), new_id])

func _replace_block(pos: Vector3i, new_id: String) -> void:
	if not placed_blocks.has(pos):
		return
	var old: Dictionary = placed_blocks[pos]
	var old_props: Dictionary = old.get("properties", {})
	_remove_block(pos)
	var props := {}
	if _is_slab(new_id):
		var half := str(old_props.get("type", "bottom"))
		props = {"type": half if half in ["bottom", "top"] else "bottom", "waterlogged": "false"}
	if _place_block(pos, new_id, props):
		selected_blocks[pos] = true
		_refresh_selection_visuals()
		_set_status("Bloque sustituido por " + new_id + ".")

func _open_mass_place_options() -> void:
	if mass_place_dialog != null and is_instance_valid(mass_place_dialog):
		mass_place_dialog.queue_free()
	mass_place_height = 3
	mass_place_mode = "walls"
	_update_mass_place_preview()
	var dialog := Window.new()
	mass_place_dialog = dialog
	dialog.title = "Configurar colocación masiva"
	dialog.size = Vector2i(430, 250) if not OS.has_feature("mobile") else Vector2i(360, 280)
	dialog.min_size = Vector2i(320, 220)
	dialog.transient = true
	add_child(dialog)
	var margin := MarginContainer.new()
	margin.add_theme_constant_override("margin_left", 16)
	margin.add_theme_constant_override("margin_right", 16)
	margin.add_theme_constant_override("margin_top", 14)
	margin.add_theme_constant_override("margin_bottom", 14)
	dialog.add_child(margin)
	var column := VBoxContainer.new()
	column.add_theme_constant_override("separation", 10)
	margin.add_child(column)
	var help := Label.new()
	help.text = "Ajusta la altura y el tipo de estructura. La vista previa se actualiza antes de colocar los bloques."
	help.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	column.add_child(help)
	var height_row := HBoxContainer.new()
	column.add_child(height_row)
	var height_label := Label.new()
	height_label.text = "Altura (bloques):"
	height_label.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	height_row.add_child(height_label)
	var height_spin := _make_spinbox(1, 128, mass_place_height, 1)
	height_spin.value_changed.connect(func(value: float) -> void:
		mass_place_height = int(value)
		_update_mass_place_preview()
	)
	height_row.add_child(height_spin)
	var mode_row := HBoxContainer.new()
	column.add_child(mode_row)
	var mode_label := Label.new()
	mode_label.text = "Construcción:"
	mode_label.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	mode_row.add_child(mode_label)
	var mode_option := OptionButton.new()
	mode_option.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	mode_option.add_item("Paredes", 0)
	mode_option.add_item("Relleno completo", 1)
	mode_option.add_item("Suelo", 2)
	mode_option.add_item("Techo", 3)
	mode_option.select(0)
	mode_option.item_selected.connect(func(index: int) -> void:
		mass_place_mode = ["walls", "solid", "floor", "ceiling"][index]
		_update_mass_place_preview()
	)
	mode_row.add_child(mode_option)
	var buttons := HBoxContainer.new()
	buttons.alignment = BoxContainer.ALIGNMENT_END
	buttons.add_theme_constant_override("separation", 8)
	column.add_child(buttons)
	var cancel_button := Button.new()
	cancel_button.text = "Cancelar"
	cancel_button.pressed.connect(_cancel_mass_placement)
	buttons.add_child(cancel_button)
	var confirm_button := Button.new()
	confirm_button.text = "Confirmar"
	confirm_button.pressed.connect(_confirm_mass_placement)
	buttons.add_child(confirm_button)
	dialog.close_requested.connect(_cancel_mass_placement)
	dialog.popup_centered()
	_set_status("Área definida. Ajusta la altura y el tipo de construcción antes de confirmar.")

func _mass_preview_box(parent: Node3D, size: Vector3, center: Vector3, material: Material) -> void:
	var instance := MeshInstance3D.new()
	var mesh := BoxMesh.new()
	mesh.size = size
	instance.mesh = mesh
	instance.position = center
	instance.material_override = material
	instance.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	parent.add_child(instance)

func _update_mass_place_preview() -> void:
	if world_root == null:
		return
	if mass_place_preview == null or not is_instance_valid(mass_place_preview):
		mass_place_preview = Node3D.new()
		mass_place_preview.name = "MassPlacementPreview"
		world_root.add_child(mass_place_preview)
	for child in mass_place_preview.get_children():
		child.queue_free()
	var material := StandardMaterial3D.new()
	material.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	material.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA
	material.albedo_color = Color(0.20, 0.72, 1.0, 0.24)
	material.no_depth_test = true
	var min_x := mini(mass_place_start.x, mass_place_end.x)
	var max_x := maxi(mass_place_start.x, mass_place_end.x)
	var min_z := mini(mass_place_start.z, mass_place_end.z)
	var max_z := maxi(mass_place_start.z, mass_place_end.z)
	var width := float(max_x - min_x + 1)
	var depth := float(max_z - min_z + 1)
	var height := float(maxi(1, mass_place_height))
	var center_x := (float(min_x + max_x) + 1.0) * 0.5
	var center_z := (float(min_z + max_z) + 1.0) * 0.5
	var bottom_y := float(mass_place_start.y) * 0.5
	var center_y := bottom_y + height * 0.5
	if mass_place_mode == "solid":
		_mass_preview_box(mass_place_preview, Vector3(width, height, depth), Vector3(center_x, center_y, center_z), material)
	elif mass_place_mode == "walls":
		_mass_preview_box(mass_place_preview, Vector3(width, height, 0.045), Vector3(center_x, center_y, float(min_z) + 0.5), material)
		if max_z != min_z:
			_mass_preview_box(mass_place_preview, Vector3(width, height, 0.045), Vector3(center_x, center_y, float(max_z) + 0.5), material)
		if max_x != min_x:
			_mass_preview_box(mass_place_preview, Vector3(0.045, height, depth), Vector3(float(min_x) + 0.5, center_y, center_z), material)
			_mass_preview_box(mass_place_preview, Vector3(0.045, height, depth), Vector3(float(max_x) + 0.5, center_y, center_z), material)
	elif mass_place_mode == "floor":
		_mass_preview_box(mass_place_preview, Vector3(width, 0.045, depth), Vector3(center_x, bottom_y + 0.5, center_z), material)
	else:
		_mass_preview_box(mass_place_preview, Vector3(width, 0.045, depth), Vector3(center_x, bottom_y + height - 0.5, center_z), material)
	mass_place_preview.visible = true

func _cancel_mass_placement() -> void:
	if mass_place_preview != null and is_instance_valid(mass_place_preview):
		mass_place_preview.visible = false
	if mass_place_dialog != null and is_instance_valid(mass_place_dialog):
		mass_place_dialog.queue_free()
	mass_place_dialog = null
	history_before.clear()
	history_active = false
	_set_status("Colocación masiva cancelada; no se han colocado bloques.")

func _confirm_mass_placement() -> void:
	if mass_place_dialog != null and is_instance_valid(mass_place_dialog):
		mass_place_dialog.queue_free()
	mass_place_dialog = null
	_apply_mass_placement(mass_place_start, mass_place_end, mass_place_height, mass_place_mode)
	if mass_place_preview != null and is_instance_valid(mass_place_preview):
		mass_place_preview.visible = false

func _apply_mass_placement(start: Vector3i, finish: Vector3i, height_layers: int = 1, mode: String = "solid") -> void:
	var min_x := mini(start.x, finish.x)
	var max_x := maxi(start.x, finish.x)
	var min_z := mini(start.z, finish.z)
	var max_z := maxi(start.z, finish.z)
	var placed_count := 0
	var attempted := 0
	var previous_block_id := ""
	var processed_mirror_positions: Dictionary = {}
	for layer in range(maxi(1, height_layers)):
		for z in range(min_z, max_z + 1):
			for x in range(min_x, max_x + 1):
				var is_edge := x == min_x or x == max_x or z == min_z or z == max_z
				var include_cell := mode == "solid" or (mode == "walls" and is_edge) or (mode == "floor" and layer == 0) or (mode == "ceiling" and layer == maxi(1, height_layers) - 1)
				if not include_cell:
					continue
				var pos := Vector3i(x, start.y + layer * 2, z)
				# A mirrored cell can also appear later in the selected rectangle.
				# Process each symmetry group once so the brush is not rerolled on
				# the opposite side of the mirror plane.
				if processed_mirror_positions.has(pos):
					continue
				attempted += 1
				var mirror_targets := _mirror_positions(pos)
				for target in mirror_targets:
					processed_mirror_positions[target] = true
				for target in mirror_targets:
					var block_id := _choose_brush_block_id(previous_block_id)
					var props: Dictionary = _default_properties_for_block(block_id)
					if _place_block(target, block_id, props, false):
						placed_count += 1
					previous_block_id = block_id
	_refresh_selection_visuals()
	_set_status("Colocación masiva (%s): %d posiciones procesadas, %d bloques nuevos." % [mode, attempted, placed_count])
	_commit_history_action()

func _place_block_with_mirror(pos: Vector3i, refresh_selection: bool = true) -> void:
	var count := 0
	var previous_block_id := ""
	for target in _mirror_positions(pos):
		# Roll the brush independently for every mirrored position. When possible,
		# avoid repeating the immediately previous material so symmetry can create
		# visibly different blocks on opposite sides.
		var block_id := _choose_brush_block_id(previous_block_id)
		var props: Dictionary = _default_properties_for_block(block_id)
		if _place_block(target, block_id, props, refresh_selection):
			count += 1
		previous_block_id = block_id
	if refresh_selection:
		_set_status("Colocados %d bloque(s)." % count)

func _mirror_positions(pos: Vector3i) -> Array[Vector3i]:
	var unique: Array[Vector3i] = []
	var seen: Dictionary = {}
	for mask in range(8):
		if (mask & 1) != 0 and not bool(mirror_axes.get("X", false)):
			continue
		if (mask & 2) != 0 and not bool(mirror_axes.get("Y", false)):
			continue
		if (mask & 4) != 0 and not bool(mirror_axes.get("Z", false)):
			continue
		var target := pos
		if (mask & 1) != 0:
			target.x = roundi(mirror_center.x * 2.0 - float(pos.x))
		if (mask & 2) != 0:
			target.y = roundi(mirror_center_y * 2.0 - float(pos.y))
		if (mask & 4) != 0:
			target.z = roundi(mirror_center.y * 2.0 - float(pos.z))
		if not seen.has(target):
			seen[target] = true
			unique.append(target)
	return unique

func _mirror_stroke_cell_processed(pos: Vector3i) -> bool:
	return painted_mirror_cells.has(pos)

func _mark_mirror_stroke_cells(pos: Vector3i) -> void:
	for target in _mirror_positions(pos):
		painted_mirror_cells[target] = true

func _reset_mirror_stroke_cells() -> void:
	painted_mirror_cells.clear()

func _rotate_offset(dx: float, dz: float, turns: int) -> Vector2:
	match posmod(turns, 4):
		0: return Vector2(dx, dz)
		1: return Vector2(-dz, dx)
		2: return Vector2(-dx, -dz)
		_: return Vector2(dz, -dx)

func _create_mirror_plane() -> void:
	for axis in ["X", "Y", "Z"]:
		var plane_node := MeshInstance3D.new()
		plane_node.name = "MirrorPlane" + axis
		var plane_mesh := PlaneMesh.new()
		plane_mesh.size = Vector2(48.0, 48.0)
		plane_node.mesh = plane_mesh
		var plane_material := StandardMaterial3D.new()
		plane_material.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
		plane_material.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA
		plane_material.albedo_color = Color(0.22, 0.72, 1.0, 0.075)
		plane_material.cull_mode = BaseMaterial3D.CULL_DISABLED
		plane_material.no_depth_test = true
		plane_node.material_override = plane_material
		world_root.add_child(plane_node)
		mirror_plane_nodes[axis] = plane_node
	_update_mirror_plane()

func _update_mirror_plane() -> void:
	# Tangential placement stays at the geometric center of the build base.
	# Each mirror's normal coordinate is independent: changing X must not
	# translate the Y/Z planes, and the same applies to the other axes.
	var min_x := floorf(BASE_CENTER.x - base_width * 0.5)
	var min_z := floorf(BASE_CENTER.y - base_length * 0.5)
	var base_center_x := min_x + base_width * 0.5
	var base_center_z := min_z + base_length * 0.5
	for axis in ["X", "Y", "Z"]:
		var plane_node := mirror_plane_nodes.get(axis) as MeshInstance3D
		if plane_node == null:
			continue
		plane_node.visible = bool(mirror_axes.get(axis, false))
		plane_node.rotation = Vector3.ZERO
		match axis:
			"X":
				plane_node.position = Vector3(mirror_center.x, 0.0, base_center_z)
				plane_node.rotation.z = PI * 0.5
			"Y":
				plane_node.position = Vector3(base_center_x, mirror_center_y, base_center_z)
			"Z":
				plane_node.position = Vector3(base_center_x, 0.0, mirror_center.y)
				plane_node.rotation.x = PI * 0.5

func _select_mirror_axis(axis: String) -> void:
	if not mirror_axes.has(axis):
		return
	mirror_axes[axis] = not bool(mirror_axes[axis])
	mirror_mode_value = 1 if mirror_axes.values().has(true) else 0
	match axis:
		"X": mirror_axis_value = 0
		"Y": mirror_axis_value = 1
		"Z": mirror_axis_value = 2
	var axis_button := mirror_axis_buttons.get(axis) as Button
	if axis_button != null:
		axis_button.button_pressed = bool(mirror_axes[axis])
	var adjust_buttons: Dictionary = mirror_axis_adjust_buttons.get(axis, {})
	for button_key in ["minus", "plus"]:
		var adjust_button := adjust_buttons.get(button_key) as Button
		if adjust_button != null:
			adjust_button.visible = bool(mirror_axes[axis])
	var adjust_stack := adjust_buttons.get("stack") as VBoxContainer
	if adjust_stack != null:
		adjust_stack.visible = bool(mirror_axes[axis])
	_update_mirror_plane()
	_set_status("Espejo: " + (", ".join(_active_mirror_axes()) if mirror_mode_value != 0 else "desactivado") + ".")

func _active_mirror_axes() -> Array[String]:
	var active_axes: Array[String] = []
	for axis in ["X", "Y", "Z"]:
		if bool(mirror_axes.get(axis, false)):
			active_axes.append(axis)
	return active_axes

func _adjust_mirror_axis(axis: String, amount: float) -> void:
	if not bool(mirror_axes.get(axis, false)):
		return
	match axis:
		"X":
			mirror_center.x += amount
		"Y":
			mirror_center_y += amount
		"Z":
			mirror_center.y += amount
	_update_mirror_plane()
	_set_status("Plano de espejo %s (coordenada mundial): %s." % [axis, str(_mirror_axis_coordinate(axis))])

func _center_mirrors() -> void:
	# Use the same integer-aligned base origin as the floor and grid. Odd
	# dimensions therefore produce an exact half-block center (e.g. 7.5).
	var min_x := floorf(BASE_CENTER.x - base_width * 0.5)
	var min_z := floorf(BASE_CENTER.y - base_length * 0.5)
	mirror_center = Vector2(min_x + base_width * 0.5, min_z + base_length * 0.5)
	_update_mirror_plane()
	_set_status("Espejos X/Z centrados en la base (coordenadas mundiales): X %s · Z %s." % [str(mirror_center.x), str(mirror_center.y)])

func _mirror_axis_coordinate(axis: String) -> float:
	match axis:
		"X": return mirror_center.x
		"Y": return mirror_center_y
		"Z": return mirror_center.y
	return 0.0

func _on_slab_half_changed(index: int) -> void:
	selected_slab_half = "bottom" if index == 0 else "top"

func _update_selection_rectangle() -> void:
	if selection_rect == null or viewport_container == null:
		return
	var origin := viewport_container.get_global_rect().position
	var low := selection_drag_start.min(selection_drag_end)
	var high := selection_drag_start.max(selection_drag_end)
	selection_rect.position = origin + low
	selection_rect.size = high - low
	selection_rect.visible = true

func _select_blocks_in_screen_rect(start: Vector2, finish: Vector2, additive: bool) -> void:
	if not additive:
		selected_blocks.clear()
	var low := start.min(finish)
	var high := start.max(finish)
	var scale := Vector2(viewport_container.size.x / maxf(float(world_viewport.size.x), 1.0), viewport_container.size.y / maxf(float(world_viewport.size.y), 1.0))
	for key in block_nodes.keys():
		var body: StaticBody3D = block_nodes[key]
		var screen := camera.unproject_position(body.global_position) * scale
		if not camera.is_position_behind(body.global_position) and screen.x >= low.x and screen.x <= high.x and screen.y >= low.y and screen.y <= high.y:
			selected_blocks[key] = true
	selected_grid_pos = selected_blocks.keys()[0] if selected_blocks.size() == 1 else null
	_refresh_selection_visuals()
	_set_status("Seleccionados %d bloque(s) mediante recuadro." % selected_blocks.size())

func _gizmo_screen_position(world_position: Vector3) -> Vector2:
	var scale := Vector2(viewport_container.size.x / maxf(float(world_viewport.size.x), 1.0), viewport_container.size.y / maxf(float(world_viewport.size.y), 1.0))
	return camera.unproject_position(world_position) * scale

func _hit_gizmo_axis(mouse_position: Vector2) -> int:
	if selection_gizmo == null or selected_blocks.is_empty():
		return -1
	var center := selection_gizmo.global_position
	var center_screen := _gizmo_screen_position(center)
	var axes := [Vector3.RIGHT, Vector3.UP, Vector3.BACK]
	var best_axis := -1
	var best_distance := 18.0
	for i in range(axes.size()):
		var end_screen := _gizmo_screen_position(center + axes[i] * 2.65)
		var segment := end_screen - center_screen
		var t := clampf((mouse_position - center_screen).dot(segment) / maxf(segment.length_squared(), 0.001), -1.0, 1.0)
		var closest_world: Vector3 = center + axes[i] * (2.65 * t)
		var closest_screen := center_screen + segment * t
		var distance := mouse_position.distance_to(closest_screen)
		if distance < best_distance and not camera.is_position_behind(closest_world):
			best_distance = distance
			best_axis = i
	return best_axis

func _begin_gizmo_drag(axis_index: int, mouse_position: Vector2) -> void:
	if selected_blocks.is_empty():
		return
	_begin_history_action()
	gizmo_dragging = true
	gizmo_drag_axis_index = axis_index
	gizmo_drag_start = mouse_position
	gizmo_drag_center = selection_gizmo.global_position
	gizmo_drag_original_selection = selected_blocks.duplicate(true)
	_set_status("Eje %s · modo %s (1 extender / 2 mover)." % [["X", "Y", "Z"][axis_index], transform_mode])

func _clear_gizmo_preview() -> void:
	if gizmo_preview_added.is_empty():
		return
	for key in gizmo_preview_added.keys():
		var pos: Vector3i = key
		if block_nodes.has(pos):
			var node: Node3D = block_nodes[pos]
			block_nodes.erase(pos)
			node.queue_free()
		placed_blocks.erase(pos)
		selected_blocks.erase(pos)
	gizmo_preview_added.clear()
	_refresh_selection_visuals()

func _update_gizmo_drag(mouse_position: Vector2) -> void:
	if not gizmo_dragging or history_before.is_empty():
		return
	var axes := [Vector3.RIGHT, Vector3.UP, Vector3.BACK]
	var axis: Vector3 = axes[gizmo_drag_axis_index]
	var screen_start := _gizmo_screen_position(gizmo_drag_center)
	var screen_end := _gizmo_screen_position(gizmo_drag_center + axis * 3.0)
	var screen_axis := screen_end - screen_start
	if screen_axis.length() < 2.0:
		return
	var world_amount := (mouse_position - gizmo_drag_start).dot(screen_axis.normalized()) / (screen_axis.length() / 3.0)
	var offset := Vector3i.ZERO
	if gizmo_drag_axis_index == 1:
		offset.y = roundi(world_amount * 2.0)
	elif gizmo_drag_axis_index == 0:
		offset.x = roundi(world_amount)
	else:
		offset.z = roundi(world_amount)
	if transform_mode == "move":
		_restore_room_state(history_before)
		selected_blocks = gizmo_drag_original_selection.duplicate(true)
		_move_selection_preview(offset)
	else:
		_clear_gizmo_preview()
		selected_blocks = gizmo_drag_original_selection.duplicate(true)
		var amount := offset.x if gizmo_drag_axis_index == 0 else offset.y if gizmo_drag_axis_index == 1 else offset.z
		_extend_selection_preview(gizmo_drag_axis_index, amount)
	_refresh_selection_visuals()

func _move_selection_preview(offset: Vector3i) -> void:
	if offset == Vector3i.ZERO:
		return
	var entries: Array = []
	for key in selected_blocks.keys():
		entries.append({"pos": key, "record": placed_blocks[key].duplicate(true)})
	var selected_cells := selected_blocks.duplicate(true)
	for entry in entries:
		var target: Vector3i = entry["pos"] + offset
		var occupied: Variant = _find_block_in_cell(target.x, floori(float(target.y) / 2.0), target.z)
		if occupied != null and not selected_cells.has(occupied):
			return
	for entry in entries:
		_remove_block(entry["pos"])
	var moved := {}
	for entry in entries:
		var target: Vector3i = entry["pos"] + offset
		var record: Dictionary = entry["record"]
		if _place_block(target, str(record["id"]), record.get("properties", {})):
			moved[target] = true
	selected_blocks = moved

func _extend_selection_preview(axis_index: int, signed_offset: int) -> void:
	if signed_offset == 0 or selected_blocks.is_empty():
		return
	var entries_by_layer: Dictionary = {}
	var min_value := 2147483647
	var max_value := -2147483647
	for key in selected_blocks.keys():
		var pos: Vector3i = key
		if not placed_blocks.has(pos):
			continue
		var value := pos.x if axis_index == 0 else pos.y if axis_index == 1 else pos.z
		min_value = mini(min_value, value)
		max_value = maxi(max_value, value)
		if not entries_by_layer.has(value):
			entries_by_layer[value] = []
		entries_by_layer[value].append({"pos":pos,"record":placed_blocks[pos]})
	if entries_by_layer.is_empty():
		return
	var unit_step := 2 if axis_index == 1 else 1
	var pattern_step := maxi(unit_step, max_value - min_value + unit_step)
	var pattern_layers := maxi(1, ceili(float(pattern_step) / float(unit_step)))
	var layers := mini(128, floori(float(abs(signed_offset)) / float(unit_step)))
	var direction := 1 if signed_offset > 0 else -1
	# Cache occupied cells once. This avoids scanning every placed block for every new block.
	var occupied_cells: Dictionary = {}
	for existing_key in placed_blocks.keys():
		var existing: Vector3i = existing_key
		occupied_cells[Vector3i(existing.x, floori(float(existing.y) / 2.0), existing.z)] = true
	var expanded := selected_blocks.duplicate(true)
	# Build one complete row at a time, copying only the selected edge layer for that row.
	for layer in range(1, layers + 1):
		var source_edge := min_value + ((layer - 1) % pattern_layers) * unit_step if direction > 0 else max_value - ((layer - 1) % pattern_layers) * unit_step
		var row: Array = entries_by_layer.get(source_edge, [])
		if row.is_empty():
			continue
		var target_axis := max_value + layer * unit_step if direction > 0 else min_value - layer * unit_step
		for entry in row:
			var source: Vector3i = entry["pos"]
			var target := Vector3i(target_axis, source.y, source.z) if axis_index == 0 else Vector3i(source.x, target_axis, source.z) if axis_index == 1 else Vector3i(source.x, source.y, target_axis)
			var cell := Vector3i(target.x, floori(float(target.y) / 2.0), target.z)
			if occupied_cells.has(cell):
				continue
			var record: Dictionary = entry["record"]
			if _place_block_fast_empty(target, str(record["id"]), record.get("properties", {})):
				occupied_cells[cell] = true
				expanded[target] = true
				if gizmo_dragging:
					gizmo_preview_added[target] = true
	selected_blocks = expanded
	_refresh_selection_visuals()

func _update_selection_gizmo() -> void:
	if selection_gizmo != null and is_instance_valid(selection_gizmo):
		selection_gizmo.queue_free()
	selection_gizmo = null
	if selected_blocks.is_empty() or world_root == null:
		return
	var min_bounds := Vector3(INF, INF, INF)
	var max_bounds := Vector3(-INF, -INF, -INF)
	for key in selected_blocks.keys():
		if not block_nodes.has(key):
			continue
		var body: StaticBody3D = block_nodes[key]
		var mesh_node := body.get_node_or_null("MeshInstance3D") as MeshInstance3D
		if mesh_node == null:
			continue
		var box := mesh_node.mesh as BoxMesh
		var half := box.size * 0.5
		min_bounds = min_bounds.min(body.global_position - half)
		max_bounds = max_bounds.max(body.global_position + half)
	if min_bounds.x == INF:
		return
	selection_gizmo = Node3D.new()
	selection_gizmo.name = "SelectionAxisGizmo"
	selection_gizmo.position = (min_bounds + max_bounds) * 0.5
	world_root.add_child(selection_gizmo)
	var colors := [Color("#ff5b5b"), Color("#70e08b"), Color("#62aaff")]
	for i in range(3):
		var axis_root := Node3D.new()
		if i == 0:
			axis_root.rotation.z = -PI * 0.5
		elif i == 2:
			axis_root.rotation.x = PI * 0.5
		var material := StandardMaterial3D.new()
		material.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
		material.no_depth_test = true
		material.render_priority = 12
		material.albedo_color = colors[i]
		material.emission_enabled = true
		material.emission = colors[i]
		material.emission_energy_multiplier = 1.6
		var shaft := MeshInstance3D.new()
		var shaft_mesh := CylinderMesh.new()
		shaft_mesh.top_radius = 0.045
		shaft_mesh.bottom_radius = 0.045
		shaft_mesh.height = 2.5
		shaft.mesh = shaft_mesh
		shaft.material_override = material
		axis_root.add_child(shaft)
		for sign in [-1.0, 1.0]:
			var handle := MeshInstance3D.new()
			if transform_mode == "extend":
				var cube := BoxMesh.new()
				cube.size = Vector3(0.32, 0.32, 0.32)
				handle.mesh = cube
				handle.position = Vector3(0, sign * 1.45, 0)
			else:
				var cone := CylinderMesh.new()
				cone.top_radius = 0.0
				cone.bottom_radius = 0.20
				cone.height = 0.48
				handle.mesh = cone
				handle.position = Vector3(0, sign * 1.55, 0)
				if sign < 0.0:
					handle.rotation.z = PI
			handle.material_override = material
			axis_root.add_child(handle)
		selection_gizmo.add_child(axis_root)

func _select_block(pos: Vector3i, ctrl_pressed: bool, shift_pressed: bool) -> void:
	if not ctrl_pressed and not shift_pressed:
		selected_blocks.clear()
	if ctrl_pressed and selected_blocks.has(pos):
		selected_blocks.erase(pos)
	else:
		selected_blocks[pos] = true
	selected_grid_pos = pos if selected_blocks.has(pos) else null
	_refresh_selection_visuals()
	_set_status("Seleccionados %d bloque(s)." % selected_blocks.size())

func _material_for_block(block_id: String, is_selected: bool) -> StandardMaterial3D:
	var material := StandardMaterial3D.new()
	var texture := _load_block_texture(block_id)
	if texture != null:
		material.albedo_texture = texture
		material.texture_filter = BaseMaterial3D.TEXTURE_FILTER_NEAREST
	else:
		material.albedo_color = _color_for_block(block_id)
	material.roughness = 0.92
	if is_selected:
		material.emission_enabled = true
		material.emission = Color("#ffd65a")
		material.emission_energy_multiplier = 0.35
	return material

func _refresh_selection_visuals() -> void:
	# Build all selected outlines into one ImmediateMesh. This avoids walking
	# every placed block and allocating twelve scene nodes per selected block.
	if world_root != null:
		if selection_outline_instance == null or not is_instance_valid(selection_outline_instance):
			selection_outline_instance = MeshInstance3D.new()
			selection_outline_instance.name = "SelectionOutlines"
			selection_outline_instance.top_level = true
			world_root.add_child(selection_outline_instance)
		var outline_mesh := ImmediateMesh.new()
		var edge_material := StandardMaterial3D.new()
		edge_material.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
		edge_material.no_depth_test = true
		edge_material.albedo_color = Color("#ffe45c")
		edge_material.emission_enabled = true
		edge_material.emission = Color("#ffb000")
		edge_material.emission_energy_multiplier = 2.2
		edge_material.render_priority = 3
		var edges := [[0,1],[1,2],[2,3],[3,0],[4,5],[5,6],[6,7],[7,4],[0,4],[1,5],[2,6],[3,7]]
		var vertices := PackedVector3Array()
		var has_edges := false
		for key in selected_blocks.keys():
			if not block_nodes.has(key):
				continue
			var body := block_nodes[key] as StaticBody3D
			var mesh_node := body.get_node_or_null("MeshInstance3D") as MeshInstance3D
			if mesh_node == null or not (mesh_node.mesh is BoxMesh):
				continue
			var box := mesh_node.mesh as BoxMesh
			var center := body.global_position
			var hx := box.size.x * 0.5 + 0.012
			var hy := box.size.y * 0.5 + 0.012
			var hz := box.size.z * 0.5 + 0.012
			var corners := [
				center + Vector3(-hx,-hy,-hz), center + Vector3(hx,-hy,-hz),
				center + Vector3(hx,-hy,hz), center + Vector3(-hx,-hy,hz),
				center + Vector3(-hx,hy,-hz), center + Vector3(hx,hy,-hz),
				center + Vector3(hx,hy,hz), center + Vector3(-hx,hy,hz)
			]
			for edge in edges:
				vertices.append(corners[edge[0]])
				vertices.append(corners[edge[1]])
			has_edges = true
		if has_edges:
			outline_mesh.surface_begin(Mesh.PRIMITIVE_LINES, edge_material)
			for vertex in vertices:
				outline_mesh.surface_add_vertex(vertex)
			outline_mesh.surface_end()
		selection_outline_instance.mesh = outline_mesh if has_edges else null
		selection_outline_instance.visible = has_edges
	if selection_actions_container != null:
		selection_actions_container.visible = not selected_blocks.is_empty()
	_update_selection_gizmo()

func _add_selection_edge(parent: Node3D, dimensions: Vector3, offset: Vector3, material: Material) -> void:
	var edge := MeshInstance3D.new()
	var edge_mesh := BoxMesh.new()
	edge_mesh.size = dimensions
	edge.mesh = edge_mesh
	edge.position = offset
	edge.material_override = material
	parent.add_child(edge)

func _copy_selection() -> void:
	if selected_blocks.is_empty():
		_set_status("Selecciona bloques para copiar.")
		return
	var keys: Array = selected_blocks.keys()
	var min_x := 2147483647
	var min_y := 2147483647
	var min_z := 2147483647
	for key in keys:
		var pos: Vector3i = key
		min_x = mini(min_x, pos.x)
		min_y = mini(min_y, pos.y)
		min_z = mini(min_z, pos.z)
	clipboard_blocks.clear()
	for key in keys:
		var pos: Vector3i = key
		var record: Dictionary = placed_blocks[pos]
		clipboard_blocks.append({"pos":[pos.x-min_x,pos.y-min_y,pos.z-min_z],"id":record["id"],"properties":record.get("properties",{}).duplicate(true)})
	clipboard_valid = true
	_set_status("Copiados %d bloque(s)." % clipboard_blocks.size())

func _paste_selection_default() -> void:
	_paste_selection(Vector3i(2, 0, 0))

func _paste_selection(offset: Vector3i) -> void:
	if not clipboard_valid or clipboard_blocks.is_empty():
		_set_status("No hay bloques copiados.")
		return
	var anchor := Vector3i.ZERO
	if not selected_blocks.is_empty():
		var keys: Array = selected_blocks.keys()
		anchor = keys[0]
		for key in keys:
			var p: Vector3i = key
			anchor.x = mini(anchor.x, p.x)
			anchor.y = mini(anchor.y, p.y)
			anchor.z = mini(anchor.z, p.z)
	_begin_history_action()
	var count := 0
	var new_selection: Dictionary = {}
	for item in clipboard_blocks:
		var p: Array = item["pos"]
		var target := anchor + offset + Vector3i(int(p[0]), int(p[1]), int(p[2]))
		if _place_block(target, str(item["id"]), item.get("properties", {})):
			new_selection[target] = true
			count += 1
	if count > 0:
		selected_blocks = new_selection
		selected_grid_pos = null
		_refresh_selection_visuals()
	_commit_history_action()
	_set_status("Pegados %d bloque(s)." % count)

func _clone_selection() -> void:
	if selected_blocks.is_empty():
		_set_status("Selecciona bloques para clonarlos.")
		return
	_copy_selection()
	_paste_selection(Vector3i(1, 0, 1))

func _rotate_selection() -> void:
	_transform_selection("rotate")

func _reflect_selection_x() -> void:
	_transform_selection("mirror_x")

func _reflect_selection_z() -> void:
	_transform_selection("mirror_z")

func _move_selection() -> void:
	if selected_blocks.is_empty():
		_set_status("Selecciona bloques para moverlos.")
		return
	var offset := Vector3i(roundi(move_x_spin.value), roundi(move_y_spin.value * 2.0), roundi(move_z_spin.value))
	_move_selection_by_offset(offset)

func _move_selection_by_offset(offset: Vector3i) -> void:
	if selected_blocks.is_empty():
		return
	if offset == Vector3i.ZERO:
		_set_status("Indica un desplazamiento distinto de cero.")
		return
	var selected_cells: Dictionary = {}
	var entries: Array = []
	for key in selected_blocks.keys():
		var source: Vector3i = key
		selected_cells[source] = true
		entries.append({"pos": source, "record": placed_blocks[source].duplicate(true)})
	for entry in entries:
		var target: Vector3i = entry["pos"] + offset
		var occupied: Variant = _find_block_in_cell(target.x, floori(float(target.y) / 2.0), target.z)
		if occupied != null and not selected_cells.has(occupied):
			_set_status("Movimiento cancelado: el destino contiene un bloque.")
			return
	_begin_history_action()
	for entry in entries:
		_remove_block(entry["pos"])
	var moved: Dictionary = {}
	for entry in entries:
		var target: Vector3i = entry["pos"] + offset
		var record: Dictionary = entry["record"]
		if _place_block(target, str(record["id"]), record.get("properties", {})):
			moved[target] = true
	selected_blocks = moved
	selected_grid_pos = null
	_refresh_selection_visuals()
	_commit_history_action()
	_set_status("Selección desplazada %s." % _position_text(offset))

func _repeat_selection() -> void:
	if selected_blocks.is_empty():
		_set_status("Selecciona bloques para repetir el patrón.")
		return
	var repeat_x := maxi(1, roundi(repeat_x_spin.value))
	var repeat_y := maxi(1, roundi(repeat_y_spin.value))
	var repeat_z := maxi(1, roundi(repeat_z_spin.value))
	if repeat_x == 1 and repeat_y == 1 and repeat_z == 1:
		_set_status("Aumenta al menos un eje para repetir el patrón.")
		return
	var min_x := 2147483647
	var min_y := 2147483647
	var min_z := 2147483647
	var max_x := -2147483647
	var max_y := -2147483647
	var max_z := -2147483647
	var entries: Array = []
	for key in selected_blocks.keys():
		var pos: Vector3i = key
		min_x = mini(min_x, pos.x); max_x = maxi(max_x, pos.x)
		min_y = mini(min_y, pos.y); max_y = maxi(max_y, pos.y)
		min_z = mini(min_z, pos.z); max_z = maxi(max_z, pos.z)
		entries.append({"pos": pos, "record": placed_blocks[pos].duplicate(true)})
	var step_x := max_x - min_x + 1
	var step_y := max_y - min_y + 2
	var step_z := max_z - min_z + 1
	_begin_history_action()
	var new_selection: Dictionary = {}
	for ix in range(repeat_x):
		for iy in range(repeat_y):
			for iz in range(repeat_z):
				for entry in entries:
					var old_pos: Vector3i = entry["pos"]
					var target := old_pos + Vector3i(ix * step_x, iy * step_y, iz * step_z)
					var record: Dictionary = entry["record"]
					if placed_blocks.has(target):
						new_selection[target] = true
						continue
					if _place_block(target, str(record["id"]), record.get("properties", {})):
						new_selection[target] = true
	selected_blocks = new_selection
	selected_grid_pos = null
	_refresh_selection_visuals()
	_commit_history_action()
	_set_status("Patrón repetido: %d × %d × %d." % [repeat_x, repeat_y, repeat_z])

func _transform_selection(operation: String) -> void:
	if selected_blocks.is_empty():
		_set_status("Selecciona bloques antes de transformar.")
		return
	var keys: Array = selected_blocks.keys()
	var min_x := 2147483647
	var max_x := -2147483647
	var min_z := 2147483647
	var max_z := -2147483647
	for key in keys:
		var p: Vector3i = key
		min_x = mini(min_x, p.x)
		max_x = maxi(max_x, p.x)
		min_z = mini(min_z, p.z)
		max_z = maxi(max_z, p.z)
	_begin_history_action()
	var entries: Array = []
	for key in keys:
		entries.append({"pos":key,"record":placed_blocks[key].duplicate(true)})
	for key in keys:
		_remove_block(key)
	var new_selection: Dictionary = {}
	for entry in entries:
		var old_pos: Vector3i = entry["pos"]
		var new_pos := old_pos
		match operation:
			"rotate":
				new_pos = Vector3i(min_x + max_z - old_pos.z, old_pos.y, min_z + old_pos.x - min_x)
			"mirror_x":
				new_pos.x = min_x + max_x - old_pos.x
			"mirror_z":
				new_pos.z = min_z + max_z - old_pos.z
		var record: Dictionary = entry["record"]
		var props: Dictionary = _transform_properties(record.get("properties", {}), operation)
		if _place_block(new_pos, str(record["id"]), props):
			new_selection[new_pos] = true
	selected_blocks = new_selection
	selected_grid_pos = null
	_refresh_selection_visuals()
	_commit_history_action()
	_set_status("Transformación aplicada a %d bloque(s)." % selected_blocks.size())

func _transform_properties(properties: Dictionary, operation: String) -> Dictionary:
	var result := properties.duplicate(true)
	if result.has("facing"):
		var facing := str(result["facing"])
		if operation == "rotate":
			result["facing"] = {"north":"east","east":"south","south":"west","west":"north"}.get(facing, facing)
		elif operation == "mirror_x":
			result["facing"] = {"east":"west","west":"east"}.get(facing, facing)
		elif operation == "mirror_z":
			result["facing"] = {"north":"south","south":"north"}.get(facing, facing)
	if result.has("axis") and operation == "rotate":
		var axis := str(result["axis"])
		if axis == "x":
			result["axis"] = "z"
		elif axis == "z":
			result["axis"] = "x"
	if result.has("rotation"):
		var r := int(str(result["rotation"]))
		if operation == "rotate":
			result["rotation"] = str(posmod(r + 4, 16))
		elif operation == "mirror_x":
			result["rotation"] = str(posmod(16 - r, 16))
		elif operation == "mirror_z":
			result["rotation"] = str(posmod(8 - r, 16))
	if result.has("shape"):
		var shape := str(result["shape"])
		if operation == "rotate":
			result["shape"] = {"north_south":"east_west","east_west":"north_south","ascending_north":"ascending_east","ascending_east":"ascending_south","ascending_south":"ascending_west","ascending_west":"ascending_north"}.get(shape, shape)
		elif operation == "mirror_x":
			result["shape"] = {"ascending_east":"ascending_west","ascending_west":"ascending_east","south_east":"south_west","south_west":"south_east","north_east":"north_west","north_west":"north_east"}.get(shape, shape)
		elif operation == "mirror_z":
			result["shape"] = {"ascending_north":"ascending_south","ascending_south":"ascending_north","south_east":"north_east","north_east":"south_east","south_west":"north_west","north_west":"south_west"}.get(shape, shape)
	return result

func _rebuild_door_markers() -> void:
	for node in door_nodes:
		if is_instance_valid(node):
			node.queue_free()
	door_nodes.clear()
	for door in room_doors:
		var marker := Node3D.new()
		world_root.add_child(marker)
		var marked_positions: Array = door.get("blocks", [])
		if not marked_positions.is_empty():
			var min_x := 2147483647
			var min_y := 2147483647
			var min_z := 2147483647
			var max_x := -2147483647
			var max_y := -2147483647
			var max_z := -2147483647
			for raw_pos in marked_positions:
				var p3 := Vector3i(int(raw_pos[0]), int(raw_pos[1]), int(raw_pos[2]))
				min_x = mini(min_x, p3.x)
				min_y = mini(min_y, p3.y)
				min_z = mini(min_z, p3.z)
				max_x = maxi(max_x, p3.x)
				max_y = maxi(max_y, p3.y)
				max_z = maxi(max_z, p3.z)
			# A translucent volume highlights the complete marked doorway region,
			# including empty cells between its marked blocks.
			var overlay := MeshInstance3D.new()
			var overlay_mesh := BoxMesh.new()
			var overlay_height := maxf(1.0, float(max_y-min_y)*0.5+1.0)
			overlay_mesh.size = Vector3(float(max_x-min_x+1)+0.025, overlay_height+0.025, float(max_z-min_z+1)+0.025)
			overlay.mesh = overlay_mesh
			overlay.position = Vector3((float(min_x+max_x)+1.0)*0.5, float(min_y)*0.5+overlay_height*0.5, (float(min_z+max_z)+1.0)*0.5)
			overlay.material_override = _door_overlay_material()
			marker.add_child(overlay)
			door_nodes.append(marker)
			continue
		var p: Array = door.get("pos", [0,0,0])
		var side := str(door.get("side", "north"))
		var width := float(door.get("width", 3))
		var height := float(door.get("height", 3))
		var center := Vector3(float(p[0]) + 0.5, float(p[1]), float(p[2]) + 0.5)
		var along_x := side == "north" or side == "south"
		var offset := 0.5 if side in ["south","east"] else -0.5
		if along_x:
			center.z += offset
		else:
			center.x += offset
		var fill_size := Vector3(width, height, 0.035) if along_x else Vector3(0.035, height, width)
		var fill_center := center + Vector3(0, height * 0.5, 0)
		var fill := MeshInstance3D.new()
		var fill_mesh := BoxMesh.new()
		fill_mesh.size = fill_size
		fill.mesh = fill_mesh
		fill.position = fill_center
		fill.material_override = _door_overlay_material()
		marker.add_child(fill)
		door_nodes.append(marker)

func _door_overlay_material() -> StandardMaterial3D:
	var material := StandardMaterial3D.new()
	material.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	material.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA
	material.albedo_color = Color(0.20, 0.88, 0.68, 0.24)
	material.emission_enabled = true
	material.emission = Color(0.08, 0.32, 0.24)
	material.emission_energy_multiplier = 0.25
	material.cull_mode = BaseMaterial3D.CULL_DISABLED
	return material

func _add_door_bar(parent: Node3D, position: Vector3, dimensions: Vector3) -> void:
	var mesh_instance := MeshInstance3D.new()
	var mesh := BoxMesh.new()
	mesh.size = dimensions
	mesh_instance.mesh = mesh
	mesh_instance.position = position
	var material := StandardMaterial3D.new()
	material.albedo_color = Color("#55e0b0")
	material.emission_enabled = true
	material.emission = Color("#1b604d")
	mesh_instance.material_override = material
	parent.add_child(mesh_instance)

func _refresh_catalog() -> void:
	if block_list == null:
		return
	block_list.clear()
	visible_catalog.clear()
	var query := search_field.text.strip_edges().to_lower() if search_field != null else ""
	for entry in block_catalog:
		var id := str(entry.get("id", ""))
		var name := str(entry.get("name", ""))
		var searchable := (id + " " + name + " " + str(entry.get("category", ""))).to_lower()
		if query.is_empty() or searchable.contains(query):
			var display_name := name
			if str(entry.get("category", "")) == "Mi Mod":
				display_name = "Mi Mod · " + name
			var index := block_list.add_item(display_name, _icon_for_block(id))
			block_list.set_item_tooltip(index, _block_tooltip(entry))
			block_list.set_item_metadata(index, id)
			visible_catalog.append(entry)
	catalog_count_label.text = "%d bloques registrados · %d resultados" % [block_catalog.size(), visible_catalog.size()]
	for i in range(visible_catalog.size()):
		if str(visible_catalog[i].get("id", "")) == selected_block_id:
			block_list.select(i)
			break

func _block_tooltip(entry: Dictionary) -> String:
	var names: Array[String] = []
	for state in entry.get("states", []):
		if state is Dictionary:
			names.append(str(state.get("name", "")))
	var description := str(entry.get("name",""))
	description += "\nCategoría: " + str(entry.get("category","Bloques"))
	if not names.is_empty():
		description += "\nPropiedades: " + ", ".join(names)
	description += "\nEstados: %s–%s" % [str(entry.get("min_state_id","?")),str(entry.get("max_state_id","?"))]
	return description

func _icon_for_block(id: String) -> Texture2D:
	if icon_cache.has(id):
		return icon_cache[id]
	var source_texture := _load_block_texture(id)
	if source_texture != null:
		var textured_image := source_texture.get_image()
		textured_image.resize(26, 26, Image.INTERPOLATE_NEAREST)
		var textured_icon := ImageTexture.create_from_image(textured_image)
		icon_cache[id] = textured_icon
		return textured_icon
	var image := Image.create(26,26,false,Image.FORMAT_RGBA8)
	var base := _color_for_block(id)
	for y in range(26):
		for x in range(26):
			var shade := 0.78 + 0.22 * (1.0 - float(y)/25.0)
			var border := x == 0 or y == 0 or x == 25 or y == 25
			image.set_pixel(x,y,base.darkened(0.28) if border else Color(base.r*shade,base.g*shade,base.b*shade,1.0))
	var texture := ImageTexture.create_from_image(image)
	icon_cache[id] = texture
	return texture

func _color_for_block(id: String) -> Color:
	var key := id.to_lower()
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
	if key.contains("mine_ore_marker"):
		return Color("#c59a42")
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
	return Color.from_hsv(float(posmod(key.hash(),360))/360.0,0.28,0.78)

func _on_search_changed(_value: String) -> void:
	_refresh_catalog()

func _open_brush_editor() -> void:
	if brush_window == null:
		_build_brush_editor()
	var screen_size := get_viewport_rect().size
	var mobile_brush := OS.has_feature("mobile")
	var target := Vector2i(maxi(280, roundi(screen_size.x * (0.92 if mobile_brush else 0.72))), maxi(300, roundi(screen_size.y * (0.82 if mobile_brush else 0.78))))
	brush_window.size = target
	_load_brush_presets()
	brush_window.popup_centered(target)

func _build_brush_editor() -> void:
	brush_window = Window.new()
	brush_window.title = "Pinceles aleatorizadores"
	var screen_size := get_viewport_rect().size
	var mobile_brush := OS.has_feature("mobile")
	brush_window.size = Vector2i(maxi(280, roundi(screen_size.x * (0.92 if mobile_brush else 0.72))), maxi(300, roundi(screen_size.y * (0.82 if mobile_brush else 0.78))))
	brush_window.min_size = Vector2i(300, 300) if mobile_brush else Vector2i(420, 360)
	brush_window.transient = true
	brush_window.exclusive = true
	brush_window.unresizable = not interface_resize_enabled
	add_child(brush_window)
	var margin := MarginContainer.new()
	margin.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	margin.add_theme_constant_override("margin_left", 12)
	margin.add_theme_constant_override("margin_right", 12)
	margin.add_theme_constant_override("margin_top", 12)
	margin.add_theme_constant_override("margin_bottom", 12)
	brush_window.add_child(margin)
	var root_box := VBoxContainer.new()
	root_box.add_theme_constant_override("separation", 8)
	margin.add_child(root_box)
	var material_search_row := BoxContainer.new()
	material_search_row.vertical = mobile_brush
	material_search_row.add_theme_constant_override("separation", 6)
	root_box.add_child(material_search_row)
	brush_material_search = LineEdit.new()
	brush_material_search.placeholder_text = "Buscar material por nombre o ID..."
	brush_material_search.clear_button_enabled = true
	brush_material_search.custom_minimum_size = Vector2(0, 40)
	brush_material_search.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	brush_material_search.text_changed.connect(_on_brush_material_search_changed)
	material_search_row.add_child(brush_material_search)
	brush_results_scroll = ScrollContainer.new()
	brush_results_scroll.custom_minimum_size = Vector2(0, 160)
	brush_results_scroll.size_flags_vertical = Control.SIZE_SHRINK_BEGIN
	brush_results_scroll.visible = false
	brush_results_scroll.add_theme_stylebox_override("panel", _panel_style("#171d25", 7))
	root_box.add_child(brush_results_scroll)
	brush_material_results = ItemList.new()
	brush_material_results.custom_minimum_size = Vector2(0, 120)
	brush_material_results.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	brush_material_results.select_mode = ItemList.SELECT_SINGLE
	brush_results_scroll.add_child(brush_material_results)
	brush_add_found_button = Button.new()
	brush_add_found_button.text = "Añadir material seleccionado"
	brush_add_found_button.custom_minimum_size = Vector2(0, 40)
	brush_add_found_button.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	brush_add_found_button.visible = false
	brush_add_found_button.pressed.connect(func() -> void:
		var selected_items: PackedInt32Array = brush_material_results.get_selected_items() if brush_material_results != null else PackedInt32Array()
		if not selected_items.is_empty():
			_add_brush_row(str(brush_material_results.get_item_metadata(selected_items[0])), 50.0)
	)
	root_box.add_child(brush_add_found_button)
	brush_search_timer = Timer.new()
	brush_search_timer.one_shot = true
	brush_search_timer.wait_time = 0.16
	brush_search_timer.timeout.connect(_refresh_brush_material_results)
	add_child(brush_search_timer)
	_refresh_brush_material_results()
	var preset_row := BoxContainer.new()
	preset_row.vertical = mobile_brush
	root_box.add_child(preset_row)
	brush_preset_option = OptionButton.new()
	brush_preset_option.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	preset_row.add_child(brush_preset_option)
	var load_button := Button.new()
	load_button.text = "Cargar"
	load_button.pressed.connect(_load_selected_brush_preset)
	preset_row.add_child(load_button)
	var delete_button := Button.new()
	delete_button.text = "Eliminar pincel"
	delete_button.pressed.connect(_delete_selected_brush_preset)
	preset_row.add_child(delete_button)
	brush_name_field = LineEdit.new()
	brush_name_field.placeholder_text = "Nombre del pincel"
	root_box.add_child(brush_name_field)
	var materials_title := Label.new()
	materials_title.name = "BrushMaterialsTitle"
	materials_title.text = "Materiales que componen el pincel"
	materials_title.add_theme_color_override("font_color", Color("#e8edf4"))
	root_box.add_child(materials_title)
	var scroll := ScrollContainer.new()
	scroll.custom_minimum_size = Vector2(0, 130)
	scroll.size_flags_vertical = Control.SIZE_EXPAND_FILL
	scroll.add_theme_stylebox_override("panel", _panel_style("#171d25", 7))
	root_box.add_child(scroll)
	brush_rows = VBoxContainer.new()
	brush_rows.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	brush_rows.custom_minimum_size = Vector2(0, 110)
	scroll.add_child(brush_rows)
	var actions := GridContainer.new()
	actions.name = "BrushActions"
	actions.columns = 2 if mobile_brush else 4
	actions.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	root_box.add_child(actions)
	var add_button := Button.new()
	add_button.text = "Añadir bloque activo"
	add_button.pressed.connect(_add_brush_row)
	actions.add_child(add_button)
	var save_button := Button.new()
	save_button.text = "Guardar pincel"
	save_button.pressed.connect(_save_brush_preset)
	actions.add_child(save_button)
	var apply_button := Button.new()
	apply_button.text = "Activar"
	apply_button.pressed.connect(_activate_brush)
	actions.add_child(apply_button)
	var clear_button := Button.new()
	clear_button.text = "Desactivar"
	clear_button.pressed.connect(_deactivate_brush)
	actions.add_child(clear_button)
	for action_button in actions.get_children():
		if action_button is Button:
			action_button.size_flags_horizontal = Control.SIZE_EXPAND_FILL
			action_button.custom_minimum_size = Vector2(0, 40)
	# Window resizing and moving are handled by dragging its native borders.
	brush_window.size_changed.connect(_on_brush_window_resized)
	brush_window.close_requested.connect(func() -> void: brush_window.hide())
	_add_brush_row(selected_block_id, 100.0)

func _clear_toolbar_drag_suppression() -> void:
	toolbar_drag_suppress_click = false

func _attach_toolbar_drag_handle(control: Control, target_scroll: ScrollContainer) -> void:
	var drag_state := {"active": false, "dragging": false}
	control.gui_input.connect(func(event: InputEvent) -> void:
		if event is InputEventMouseButton and event.button_index == MOUSE_BUTTON_LEFT:
			if event.pressed:
				drag_state.active = true
				drag_state.dragging = false
			else:
				drag_state.active = false
				if bool(drag_state.dragging):
					call_deferred("_clear_toolbar_drag_suppression")
		elif event is InputEventMouseMotion and bool(drag_state.active):
			var motion := event as InputEventMouseMotion
			if absf(motion.relative.x) > 2.0:
				drag_state.dragging = true
				toolbar_drag_suppress_click = true
				target_scroll.scroll_horizontal = maxi(0, target_scroll.scroll_horizontal - roundi(motion.relative.x))
				control.accept_event()
	)

func _attach_window_drag_handle(control: Control, target_window: Window) -> void:
	var drag_state := {"active": false, "moved": false}
	control.gui_input.connect(func(event: InputEvent) -> void:
		if not window_move_enabled:
			return
		if event is InputEventMouseButton and event.button_index == MOUSE_BUTTON_LEFT:
			if event.pressed:
				drag_state.active = true
				drag_state.moved = false
			else:
				drag_state.active = false
		elif event is InputEventMouseMotion and bool(drag_state.active):
			var motion := event as InputEventMouseMotion
			if motion.relative.length() > 1.0:
				drag_state.moved = true
				target_window.position += Vector2i(roundi(motion.relative.x), roundi(motion.relative.y))
				control.accept_event()
	)

func _attach_window_resize_grip(grip: Button, target_window: Window) -> void:
	grip.visible = interface_resize_enabled
	var resize_state := {"active": false}
	grip.gui_input.connect(func(event: InputEvent) -> void:
		if event is InputEventMouseButton and event.button_index == MOUSE_BUTTON_LEFT:
			resize_state.active = event.pressed
		elif event is InputEventMouseMotion and bool(resize_state.active):
			var motion := event as InputEventMouseMotion
			target_window.size = Vector2i(
				maxi(target_window.min_size.x, target_window.size.x + roundi(motion.relative.x)),
				maxi(target_window.min_size.y, target_window.size.y + roundi(motion.relative.y))
			)
			grip.accept_event()
	)

func _on_brush_window_resized() -> void:
	if brush_window == null:
		return
	var actions := brush_window.find_child("BrushActions", true, false) as GridContainer
	if actions == null:
		return
	var available_width := brush_window.size.x
	actions.columns = 2 if available_width < 520 else (3 if available_width < 760 else 4)
	for child in actions.get_children():
		if child is Button:
			child.size_flags_horizontal = Control.SIZE_EXPAND_FILL

func _on_brush_material_search_changed(query: String) -> void:
	if brush_material_search != null and brush_material_search.text != query:
		brush_material_search.text = query
	var searching := not query.strip_edges().is_empty()
	if brush_results_scroll != null:
		brush_results_scroll.visible = searching
	if brush_add_found_button != null:
		brush_add_found_button.visible = searching
	if brush_search_timer != null:
		brush_search_timer.start()

func _refresh_brush_material_results() -> void:
	if brush_material_results == null:
		return
	brush_material_results.clear()
	var normalized_query := brush_material_search.text.strip_edges().to_lower() if brush_material_search != null else ""
	if brush_results_scroll != null:
		brush_results_scroll.visible = not normalized_query.is_empty()
	var matches: Array[Dictionary] = []
	for entry in block_catalog:
		var id := str(entry.get("id", ""))
		var name := str(entry.get("name", ""))
		var category := str(entry.get("category", "Bloques"))
		var searchable := (name + " " + id + " " + category).to_lower()
		if normalized_query.is_empty() or searchable.contains(normalized_query):
			var score := 0
			if normalized_query.is_empty(): score = 2
			elif name.to_lower().begins_with(normalized_query) or id.to_lower().begins_with(normalized_query): score = 0
			else: score = 1
			matches.append({"entry": entry, "score": score})
	matches.sort_custom(func(a: Dictionary, b: Dictionary) -> bool:
		if int(a.score) != int(b.score): return int(a.score) < int(b.score)
		return str(a.entry.get("name", "")).naturalnocasecmp_to(str(b.entry.get("name", ""))) < 0
	)
	for match in matches:
		var entry: Dictionary = match.entry
		var id := str(entry.get("id", ""))
		var category := str(entry.get("category", "Bloques"))
		brush_material_results.add_item("[%s] %s" % [category, str(entry.get("name", id))])
		brush_material_results.set_item_metadata(brush_material_results.item_count - 1, id)
	if brush_material_results.item_count > 0:
		brush_material_results.select(0)

func _add_brush_row(block_id: String = "", weight: float = 50.0) -> void:
	if brush_rows == null:
		return
	var row := HBoxContainer.new()
	row.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	var picker := OptionButton.new()
	picker.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	for entry in block_catalog:
		picker.add_item(str(entry.get("name", entry.get("id", ""))))
		picker.set_item_metadata(picker.item_count - 1, str(entry.get("id", "")))
		if str(entry.get("id", "")) == block_id:
			picker.select(picker.item_count - 1)
	if picker.item_count > 0 and block_id.is_empty():
		for i in range(picker.item_count):
			if str(picker.get_item_metadata(i)) == selected_block_id:
				picker.select(i)
				break
	row.add_child(picker)
	var percent := _make_spinbox(0, 100, weight, 1)
	percent.prefix = "%"
	percent.custom_minimum_size = Vector2(100, 40)
	picker.custom_minimum_size = Vector2(180, 40)
	row.add_child(percent)
	var remove := Button.new()
	remove.text = "Quitar"
	remove.custom_minimum_size = Vector2(78, 40)
	remove.pressed.connect(func() -> void: row.queue_free())
	row.set_meta("block_picker", picker)
	row.set_meta("weight_picker", percent)
	row.add_child(remove)
	brush_rows.add_child(row)

func _read_brush_rows() -> Array[Dictionary]:
	var result: Array[Dictionary] = []
	if brush_rows == null:
		return result
	for child in brush_rows.get_children():
		var picker := child.get_meta("block_picker") as OptionButton
		var weight := child.get_meta("weight_picker") as SpinBox
		if picker == null or weight == null or picker.item_count == 0 or weight.value <= 0.0:
			continue
		result.append({"id":str(picker.get_item_metadata(picker.selected)), "weight":weight.value})
	return result

func _save_brush_preset() -> void:
	var entries := _read_brush_rows()
	var preset_name := brush_name_field.text.strip_edges()
	if entries.is_empty() or preset_name.is_empty():
		_set_status("Indica un nombre y añade al menos un bloque con porcentaje mayor que cero.")
		return
	brush_presets[preset_name] = entries
	var file := FileAccess.open("user://brush_presets.json", FileAccess.WRITE)
	if file != null:
		file.store_string(JSON.stringify(brush_presets))
	_refresh_brush_preset_list(preset_name)
	_set_status("Pincel guardado: " + preset_name)

func _delete_selected_brush_preset() -> void:
	if brush_preset_option == null or brush_preset_option.item_count == 0 or brush_preset_option.selected < 0:
		_set_status("Selecciona un pincel guardado para eliminarlo.")
		return
	var preset_name := str(brush_preset_option.get_item_metadata(brush_preset_option.selected))
	if not brush_presets.has(preset_name):
		return
	brush_presets.erase(preset_name)
	var file := FileAccess.open("user://brush_presets.json", FileAccess.WRITE)
	if file != null:
		file.store_string(JSON.stringify(brush_presets))
	_refresh_brush_preset_list()
	brush_name_field.text = ""
	_set_status("Pincel eliminado: " + preset_name)

func _load_brush_presets() -> void:
	if FileAccess.file_exists("user://brush_presets.json"):
		var parsed: Variant = JSON.parse_string(FileAccess.get_file_as_string("user://brush_presets.json"))
		if parsed is Dictionary:
			brush_presets = parsed
	_refresh_brush_preset_list()

func _refresh_brush_preset_list(select_name: String = "") -> void:
	if brush_preset_option == null:
		return
	brush_preset_option.clear()
	var names: Array = brush_presets.keys()
	names.sort()
	for preset_name in names:
		brush_preset_option.add_item(str(preset_name))
		brush_preset_option.set_item_metadata(brush_preset_option.item_count - 1, str(preset_name))
		if str(preset_name) == select_name:
			brush_preset_option.select(brush_preset_option.item_count - 1)

func _load_selected_brush_preset() -> void:
	if brush_preset_option == null or brush_preset_option.item_count == 0:
		return
	if brush_preset_option.selected < 0:
		return
	var preset_name := str(brush_preset_option.get_item_metadata(brush_preset_option.selected))
	if not brush_presets.has(preset_name):
		return
	for child in brush_rows.get_children():
		child.queue_free()
	for entry in brush_presets[preset_name]:
		_add_brush_row(str(entry.get("id", selected_block_id)), float(entry.get("weight", 50.0)))
	brush_name_field.text = preset_name

func _activate_brush() -> void:
	active_brush = _read_brush_rows()
	brush_random = not active_brush.is_empty()
	brush_window.hide()
	_set_status("Pincel aleatorio activado: %d tipos de bloque." % active_brush.size())

func _deactivate_brush() -> void:
	active_brush.clear()
	brush_random = false
	brush_window.hide()
	_set_status("Pincel aleatorio desactivado; se usa el bloque activo.")

func _choose_brush_block_id(excluded_id: String = "") -> String:
	if not brush_random or active_brush.is_empty():
		return selected_block_id
	var candidates: Array[Dictionary] = []
	var total := 0.0
	for entry in active_brush:
		var id := str(entry.get("id", selected_block_id))
		var weight := maxf(0.0, float(entry.get("weight", 0.0)))
		if weight <= 0.0:
			continue
		if not excluded_id.is_empty() and id == excluded_id:
			continue
		candidates.append({"id": id, "weight": weight})
		total += weight
	# If every enabled material was excluded (e.g. a one-material brush),
	# fall back to the full brush so it continues to work normally.
	if candidates.is_empty() and not excluded_id.is_empty():
		return _choose_brush_block_id()
	if total <= 0.0:
		return selected_block_id
	var roll := randf() * total
	for entry in candidates:
		roll -= float(entry["weight"])
		if roll <= 0.0:
			return str(entry["id"])
	return str(candidates.back().get("id", selected_block_id))

func _on_catalog_item_selected(index: int) -> void:
	if index < 0 or index >= visible_catalog.size():
		return
	var entry: Dictionary = visible_catalog[index]
	selected_block_id = str(entry.get("id","minecraft:stone"))
	selected_block_name = str(entry.get("name",selected_block_id))
	_refresh_block_property_controls()
	_update_selected_block_label()
	_set_status("Bloque seleccionado: " + selected_block_name)

func _update_selected_block_label() -> void:
	if selected_block_label != null:
		selected_block_label.text = "Bloque activo: " + selected_block_name
	if selected_block_detail != null:
		selected_block_detail.text = selected_block_name
	if selected_block_preview != null:
		selected_block_preview.texture = _icon_for_block(selected_block_id)

func _set_tool(name: String) -> void:
	current_tool = name
	for key in toolbar_buttons:
		(toolbar_buttons[key] as Button).button_pressed = str(key) == name
	_set_status("Herramienta activa: " + name)

func _toggle_interface_resize() -> void:
	interface_resize_enabled = not interface_resize_enabled
	if interface_resize_button != null:
		interface_resize_button.button_pressed = interface_resize_enabled
	_set_window_resize_state(self, interface_resize_enabled)
	_set_status("Edición de interfaces " + ("activada: arrastra los bordes para cambiar el tamaño." if interface_resize_enabled else "desactivada."))

func _set_window_resize_state(node: Node, enabled: bool) -> void:
	for child in node.get_children():
		if child is Window:
			(child as Window).unresizable = not enabled
		_set_window_resize_state(child, enabled)

func _toggle_catalog_anchor() -> void:
	if catalog_panel == null or root_layout == null:
		return
	catalog_is_floating = not catalog_is_floating
	if catalog_is_floating:
		if catalog_panel.get_parent() != null:
			catalog_panel.get_parent().remove_child(catalog_panel)
		add_child(catalog_panel)
		catalog_panel.set_anchors_preset(Control.PRESET_TOP_LEFT)
		catalog_panel.position = Vector2(maxf(12.0, size.x - 330.0), 62.0)
		catalog_panel.size = Vector2(320.0, maxf(260.0, size.y - 90.0))
		catalog_panel.custom_minimum_size = Vector2(280.0, 260.0)
		catalog_panel.z_index = 80
		catalog_panel.visible = true
		if catalog_anchor_button != null:
			catalog_anchor_button.text = "Anclar"
	else:
		if catalog_panel.get_parent() != null:
			catalog_panel.get_parent().remove_child(catalog_panel)
		root_layout.add_child(catalog_panel)
		catalog_panel.z_index = 0
		if catalog_anchor_button != null:
			catalog_anchor_button.text = "Desanclar"
		_set_responsive_layout(OS.has_feature("mobile"), OS.has_feature("mobile") and size.x > size.y)
	_set_status("Biblioteca " + ("desanclada: puedes moverla y redimensionarla desde sus bordes." if catalog_is_floating else ("anclada arriba." if catalog_dock_position == "top" else "anclada a la derecha.")))

func _toggle_catalog_dock_position() -> void:
	catalog_dock_position = "top" if catalog_dock_position == "right" else "right"
	if catalog_dock_button != null:
		catalog_dock_button.text = "Derecha" if catalog_dock_position == "top" else "Arriba"
		catalog_dock_button.tooltip_text = "Anclar la biblioteca a la derecha" if catalog_dock_position == "top" else "Anclar la biblioteca en la parte superior"
	if not catalog_is_floating:
		_set_responsive_layout(OS.has_feature("mobile"), OS.has_feature("mobile") and size.x > size.y)
	_set_status("La biblioteca se anclará " + ("arriba." if catalog_dock_position == "top" else "a la derecha.") + (" Pulsa Anclar para colocarla." if catalog_is_floating else ""))

func _on_catalog_panel_edge_input(event: InputEvent) -> void:
	if not catalog_is_floating:
		return
	if event is InputEventMouseButton and event.button_index == MOUSE_BUTTON_LEFT:
		if event.pressed:
			var local := (event as InputEventMouseButton).position
			var rect := catalog_panel.get_rect()
			var edge := 10.0
			var on_right_or_bottom := local.x >= rect.size.x - edge or local.y >= rect.size.y - edge
			var on_any_edge := local.x <= edge or local.y <= edge or on_right_or_bottom
			catalog_edge_resize_active = interface_resize_enabled and on_right_or_bottom
			catalog_edge_move_active = on_any_edge and not catalog_edge_resize_active
			catalog_edge_anchor = get_global_mouse_position()
			catalog_edge_start_size = catalog_panel.size
		else:
			catalog_edge_resize_active = false
			catalog_edge_move_active = false
		catalog_panel.accept_event()
	elif event is InputEventMouseMotion:
		var motion := event as InputEventMouseMotion
		if catalog_edge_resize_active:
			var delta := get_global_mouse_position() - catalog_edge_anchor
			catalog_panel.size = Vector2(
				clampf(catalog_edge_start_size.x + delta.x, 220.0, maxf(240.0, size.x * 0.75)),
				clampf(catalog_edge_start_size.y + delta.y, 220.0, maxf(240.0, size.y * 0.9))
			)
			catalog_panel.custom_minimum_size = catalog_panel.size
			catalog_panel.accept_event()
		elif catalog_edge_move_active:
			catalog_panel.global_position += motion.relative
			catalog_panel.accept_event()

func _on_catalog_resize_input(event: InputEvent) -> void:
	if not interface_resize_enabled:
		return
	if event is InputEventMouseButton and event.button_index == MOUSE_BUTTON_LEFT:
		catalog_resize_active = event.pressed
	elif event is InputEventMouseMotion and catalog_resize_active:
		var motion := event as InputEventMouseMotion
		var new_width := clampf(catalog_panel.size.x + motion.relative.x, 220.0, maxf(240.0, size.x * 0.65))
		catalog_panel.custom_minimum_size.x = new_width
		if catalog_is_floating:
			catalog_panel.size.x = new_width
		if catalog_panel != null:
			catalog_panel.accept_event()

func _on_tool_resize_input(event: InputEvent) -> void:
	if not interface_resize_enabled:
		return
	if event is InputEventMouseButton and event.button_index == MOUSE_BUTTON_LEFT:
		tool_resize_active = event.pressed
	elif event is InputEventMouseMotion and tool_resize_active:
		var motion := event as InputEventMouseMotion
		tool_panel_container.custom_minimum_size.y = clampf(tool_panel_container.custom_minimum_size.y + motion.relative.y, 72.0, 280.0)
		tool_panel_container.accept_event()

func _cycle_catalog_block(direction: int) -> void:
	if visible_catalog.is_empty():
		return
	var current_index := -1
	for index in range(visible_catalog.size()):
		if str(visible_catalog[index].get("id", "")) == selected_block_id:
			current_index = index
			break
	var next_index := posmod(current_index + direction, visible_catalog.size())
	block_list.select(next_index)
	block_list.ensure_current_is_visible()
	_on_catalog_item_selected(next_index)

func _set_status(message: String) -> void:
	if status_label != null:
		status_label.text = message
		status_label.tooltip_text = message

func _snapshot_room_state() -> Dictionary:
	var blocks_copy: Dictionary = {}
	for key in placed_blocks.keys():
		blocks_copy[key] = placed_blocks[key].duplicate(true)
	return {"blocks": blocks_copy, "doors": room_doors.duplicate(true), "base_width": base_width, "base_length": base_length}

func _begin_history_action() -> void:
	if history_active:
		return
	history_before = _snapshot_room_state()
	history_active = true

func _commit_history_action() -> void:
	if not history_active:
		return
	var after := _snapshot_room_state()
	var changed: bool = bool(history_before.get("blocks", {}) != after.get("blocks", {}) or history_before.get("doors", []) != after.get("doors", []) or history_before.get("base_width", 48.0) != after.get("base_width", 48.0) or history_before.get("base_length", 48.0) != after.get("base_length", 48.0))
	if changed:
		undo_stack.append(history_before.duplicate(true))
		if undo_stack.size() > 100:
			undo_stack.pop_front()
		redo_stack.clear()
	history_before.clear()
	history_active = false

func _restore_room_state(snapshot: Dictionary) -> void:
	for node in block_nodes.values():
		if is_instance_valid(node):
			(node as Node3D).queue_free()
	block_nodes.clear()
	placed_blocks.clear()
	selected_blocks.clear()
	selected_grid_pos = null
	base_width = float(snapshot.get("base_width", base_width))
	base_length = float(snapshot.get("base_length", base_length))
	_update_base_geometry()
	var restored_blocks: Dictionary = snapshot.get("blocks", {}).duplicate(true)
	for key in restored_blocks.keys():
		placed_blocks[key] = restored_blocks[key].duplicate(true)
	for key in placed_blocks.keys():
		var record: Dictionary = placed_blocks[key]
		if str(record.get("id", "minecraft:air")) not in AIR_IDS:
			_add_block_visual(key, str(record.get("id", "minecraft:stone")), record.get("properties", {}), true, str(record.get("layer", "Decoración")))
	room_doors = snapshot.get("doors", []).duplicate(true)
	_rebuild_door_markers()
	_refresh_selection_visuals()

func _undo() -> void:
	if undo_stack.is_empty():
		_set_status("No hay acciones que deshacer.")
		return
	if history_active:
		_commit_history_action()
	redo_stack.append(_snapshot_room_state())
	var snapshot: Dictionary = undo_stack.pop_back()
	_restore_room_state(snapshot)
	_set_status("Acción deshecha. Ctrl+Y para rehacer.")

func _redo() -> void:
	if redo_stack.is_empty():
		_set_status("No hay acciones que rehacer.")
		return
	undo_stack.append(_snapshot_room_state())
	var snapshot: Dictionary = redo_stack.pop_back()
	_restore_room_state(snapshot)
	_set_status("Acción rehecha. Ctrl+Z para deshacer.")

func _delete_block_under_mouse() -> void:
	if viewport_container == null:
		return
	var hit := _raycast_world(viewport_container.get_local_mouse_position())
	if hit.is_empty() or not hit.has("grid_pos"):
		_set_status("No hay ningún bloque bajo el cursor.")
		return
	var pos: Vector3i = hit["grid_pos"]
	_begin_history_action()
	var removed_count := _remove_block_with_mirror(pos)
	_commit_history_action()
	_set_status("Eliminados %d bloque(s) con espejo: %s" % [removed_count, str(hit.get("collider").get_meta("block_id", ""))])

func _new_room() -> void:
	_begin_history_action()
	_clear_room()
	_commit_history_action()
	_set_status("Habitación nueva.")

func _clear_room() -> void:
	for node in block_nodes.values():
		(node as Node3D).queue_free()
	block_nodes.clear()
	placed_blocks.clear()
	selected_blocks.clear()
	selected_grid_pos = null
	room_doors.clear()
	_rebuild_door_markers()
	_refresh_selection_visuals()

func _open_room_dialog() -> void:
	_show_file_dialog(FileDialog.FILE_MODE_OPEN_FILE, "Abrir habitación", PackedStringArray(["*.mroom ; Mi Mod Room"]), _load_room_from_path)

func _save_room_dialog() -> void:
	if not active_project_path.is_empty():
		_save_room_to_path(active_project_path)
		return
	_show_file_dialog(FileDialog.FILE_MODE_SAVE_FILE, "Guardar habitación", PackedStringArray(["*.mroom ; Mi Mod Room"]), _save_room_to_path, "room.mroom")

func _export_nbt_dialog() -> void:
	_show_file_dialog(FileDialog.FILE_MODE_SAVE_FILE, "Exportar estructura Minecraft", PackedStringArray(["*.nbt ; Minecraft structure NBT"]), _export_nbt_to_path, "structure.nbt")

func _show_file_dialog(mode: FileDialog.FileMode, title_text: String, filters: PackedStringArray, callback: Callable, default_name: String = "") -> void:
	var dialog := FileDialog.new()
	dialog.file_mode = mode
	dialog.access = FileDialog.ACCESS_FILESYSTEM
	dialog.title = title_text
	dialog.filters = filters
	dialog.current_file = default_name
	dialog.size = Vector2i(360, 620) if OS.has_feature("mobile") else Vector2i(760,520)
	dialog.file_selected.connect(callback)
	add_child(dialog)
	dialog.popup_centered_ratio(0.92 if OS.has_feature("mobile") else 0.8)

func _room_origin_bounds() -> Dictionary:
	if placed_blocks.is_empty():
		return {"origin":Vector3i.ZERO,"size":Vector3i.ONE}
	var min_x := 2147483647
	var min_y := 2147483647
	var min_z := 2147483647
	var max_x := -2147483647
	var max_y := -2147483647
	var max_z := -2147483647
	for key in placed_blocks.keys():
		var p: Vector3i = key
		var y := floori(float(p.y)/2.0)
		min_x=mini(min_x,p.x); min_y=mini(min_y,y); min_z=mini(min_z,p.z)
		max_x=maxi(max_x,p.x); max_y=maxi(max_y,y); max_z=maxi(max_z,p.z)
	return {"origin":Vector3i(min_x,min_y,min_z),"size":Vector3i(max_x-min_x+1,max_y-min_y+1,max_z-min_z+1)}

func _serialize_room() -> String:
	var bounds := _room_origin_bounds()
	var origin: Vector3i = bounds["origin"]
	var size: Vector3i = bounds["size"]
	var keys: Array = placed_blocks.keys()
	keys.sort_custom(_sort_block_positions)
	var block_rows: Array = []
	for key in keys:
		var p: Vector3i = key
		var record: Dictionary = placed_blocks[p]
		block_rows.append({"pos":[p.x-origin.x,p.y-origin.y*2,p.z-origin.z],"id":record["id"],"properties":record.get("properties",{}).duplicate(true),"layer":record.get("layer","Decoración")})
	var doors: Array = []
	for door in room_doors:
		var p: Array = door.get("pos",[0,0,0])
		var row := {"side":door.get("side","north"),"pos":[int(p[0])-origin.x,int(p[1])-origin.y,int(p[2])-origin.z],"width":int(door.get("width",3)),"height":int(door.get("height",3))}
		var marked: Array = []
		for raw_pos in door.get("blocks", []):
			marked.append([int(raw_pos[0])-origin.x,int(raw_pos[1])-origin.y*2,int(raw_pos[2])-origin.z])
		if not marked.is_empty():
			row["blocks"] = marked
		doors.append(row)
	return JSON.stringify({
		"format":"mi_mod_room",
		"format_version":1,
		"application_version":APP_VERSION,
		"minecraft":"java",
		"minecraft_version":MINECRAFT_VERSION,
		"coordinate_unit":"block",
		"slab_y_unit":"half_block",
		"origin":[origin.x,origin.y,origin.z],
		"size":[size.x,size.y,size.z],
		"base":[int(base_width),int(base_length)],
		"layers":layer_names,
		"layer_visibility":layer_visibility,
		"active_layer":active_layer_name,
		"blocks":block_rows,
		"doors":doors
	},"\t")

func _sort_block_positions(a: Variant,b: Variant) -> bool:
	var p: Vector3i=a
	var q: Vector3i=b
	if p.y != q.y: return p.y < q.y
	if p.z != q.z: return p.z < q.z
	return p.x < q.x

func _save_room_to_path(path: String) -> void:
	var file := FileAccess.open(path,FileAccess.WRITE)
	if file == null:
		_set_status("No se pudo guardar: "+error_string(FileAccess.get_open_error()))
		return
	file.store_string(_serialize_room())
	file.close()
	_update_project_saved_timestamp(path)
	_set_status("Habitación guardada: "+path.get_file())

func _update_project_saved_timestamp(path: String) -> void:
	var index_path := "user://dungeon_creator/projects/index.json"
	if not FileAccess.file_exists(index_path):
		return
	var parsed: Variant = JSON.parse_string(FileAccess.get_file_as_string(index_path))
	if not (parsed is Dictionary):
		return
	var changed := false
	for project in parsed.get("projects", []):
		if str(project.get("file", "")) == path:
			project["updated"] = int(Time.get_unix_time_from_system())
			changed = true
	if changed:
		var file := FileAccess.open(index_path, FileAccess.WRITE)
		if file != null:
			file.store_string(JSON.stringify(parsed, "\t"))
			file.close()

func _load_room_from_path(path: String) -> void:
	var file := FileAccess.open(path,FileAccess.READ)
	if file == null:
		_set_status("No se pudo abrir: "+error_string(FileAccess.get_open_error()))
		return
	var parsed: Variant=JSON.parse_string(file.get_as_text())
	file.close()
	if not (parsed is Dictionary) or parsed.get("format","") != "mi_mod_room":
		_set_status("El archivo no es un .mroom válido.")
		return
	if parsed.get("minecraft_version","") != MINECRAFT_VERSION:
		_set_status("La habitación no corresponde a Minecraft "+MINECRAFT_VERSION+".")
		return
	var origin_data: Array=parsed.get("origin",[0,0,0])
	var origin:=Vector3i(int(origin_data[0]),int(origin_data[1]),int(origin_data[2]))
	_begin_history_action()
	_clear_room()
	layer_names = []
	for layer in parsed.get("layers", ["Suelo", "Paredes", "Techo", "Decoración"]):
		if not layer_names.has(str(layer)):
			layer_names.append(str(layer))
	if layer_names.is_empty():
		layer_names = ["Suelo", "Paredes", "Techo", "Decoración"]
	var loaded_visibility: Variant = parsed.get("layer_visibility", {})
	if loaded_visibility is Dictionary:
		for layer in loaded_visibility.keys():
			layer_visibility[str(layer)] = bool(loaded_visibility[layer])
	for layer in layer_names:
		if not layer_visibility.has(layer):
			layer_visibility[layer] = true
	active_layer_name = str(parsed.get("active_layer", active_layer_name))
	if not layer_names.has(active_layer_name):
		active_layer_name = layer_names[0]
	var base_data: Array = parsed.get("base", [int(base_width), int(base_length)])
	if base_data.size() >= 2:
		base_width = clampf(float(base_data[0]), 4.0, 256.0)
		base_length = clampf(float(base_data[1]), 4.0, 256.0)
		_update_base_geometry()
	for entry in parsed.get("blocks",[]):
		var rel: Array=entry.get("pos",[0,0,0])
		var rel_y:=int(rel[1])
		var absolute_y:=(origin.y+floori(float(rel_y)/2.0))*2+posmod(rel_y,2)
		var previous_layer := active_layer_name
		active_layer_name = str(entry.get("layer", "Decoración"))
		if not layer_names.has(active_layer_name):
			layer_names.append(active_layer_name)
			layer_visibility[active_layer_name] = true
		_place_block(Vector3i(origin.x+int(rel[0]),absolute_y,origin.z+int(rel[2])),str(entry.get("id","minecraft:stone")),entry.get("properties",{}))
		active_layer_name = previous_layer
	for door in parsed.get("doors",[]):
		var p: Array=door.get("pos",[0,0,0])
		var restored_door := {"side":door.get("side","north"),"pos":[origin.x+int(p[0]),origin.y+int(p[1]),origin.z+int(p[2])],"width":int(door.get("width",3)),"height":int(door.get("height",3))}
		var marked: Array = []
		for raw_pos in door.get("blocks", []):
			marked.append([origin.x+int(raw_pos[0]),origin.y*2+int(raw_pos[1]),origin.z+int(raw_pos[2])])
		if not marked.is_empty():
			restored_door["blocks"] = marked
		room_doors.append(restored_door)
	_rebuild_door_markers()
	_commit_history_action()
	_set_status("Habitación cargada: %d bloques, %d entradas." % [placed_blocks.size(),room_doors.size()])

func _export_nbt_to_path(path: String) -> void:
	if placed_blocks.is_empty():
		_set_status("Añade bloques antes de exportar.")
		return
	var nbt_bytes := _build_nbt_bytes()
	# FileAccess.open_compressed adds a Godot-specific wrapper. Minecraft expects
	# a plain GZIP stream, so compress the NBT byte array and write it unchanged.
	var gzip_bytes := nbt_bytes.compress(FileAccess.COMPRESSION_GZIP)
	if gzip_bytes.size() < 18 or gzip_bytes[0] != 31 or gzip_bytes[1] != 139:
		_set_status("No se pudo generar una cabecera GZIP válida.")
		return
	var file := FileAccess.open(path,FileAccess.WRITE)
	if file == null:
		_set_status("No se pudo crear el NBT: "+error_string(FileAccess.get_open_error()))
		return
	file.store_buffer(gzip_bytes)
	file.close()
	_set_status("NBT GZIP exportado: "+path.get_file())

func _build_nbt_bytes() -> PackedByteArray:
	var bounds:=_room_origin_bounds()
	var origin: Vector3i=bounds["origin"]
	var size: Vector3i=bounds["size"]
	var keys: Array=placed_blocks.keys()
	keys.sort_custom(_sort_block_positions)
	var palette: Array=[]
	var lookup: Dictionary={}
	var blocks: Array=[]
	for key in keys:
		var p: Vector3i=key
		var record: Dictionary=placed_blocks[p]
		var id:=str(record["id"])
		var props: Dictionary=record.get("properties",{}).duplicate(true)
		var palette_key:=_palette_key(id,props)
		if not lookup.has(palette_key):
			lookup[palette_key]=palette.size()
			palette.append({"id":id,"properties":props})
		blocks.append({"pos":[p.x-origin.x,floori(float(p.y)/2.0)-origin.y,p.z-origin.z],"state":int(lookup[palette_key])})

	var out:=PackedByteArray()
	_nbt_u8(out,10); _nbt_string(out,"")
	_nbt_tag_int(out,"DataVersion",MINECRAFT_DATA_VERSION)
	_nbt_list_header(out,"size",3,3)
	_nbt_i32(out,size.x); _nbt_i32(out,size.y); _nbt_i32(out,size.z)
	_nbt_list_header(out,"palette",10,palette.size())
	for entry in palette:
		_nbt_tag_string(out,"Name",str(entry["id"]))
		var props: Dictionary=entry["properties"]
		if not props.is_empty():
			_nbt_u8(out,10); _nbt_string(out,"Properties")
			var names: Array=props.keys(); names.sort()
			for name in names:
				_nbt_tag_string(out,str(name),str(props[name]))
			_nbt_u8(out,0)
		_nbt_u8(out,0)
	_nbt_list_header(out,"blocks",10,blocks.size())
	for row in blocks:
		_nbt_list_header(out,"pos",3,3)
		_nbt_i32(out,int(row["pos"][0])); _nbt_i32(out,int(row["pos"][1])); _nbt_i32(out,int(row["pos"][2]))
		_nbt_tag_int(out,"state",int(row["state"]))
		_nbt_u8(out,0)
	_nbt_list_header(out,"entities",10,0)
	_write_nbt_mod_metadata(out,room_doors,origin)
	_nbt_u8(out,0)
	return out

func _palette_key(id: String,properties: Dictionary) -> String:
	var names: Array=properties.keys(); names.sort()
	var ordered: Dictionary={}
	for name in names: ordered[str(name)]=str(properties[name])
	return id+"|"+JSON.stringify(ordered)

func _write_nbt_mod_metadata(out: PackedByteArray,doors: Array,origin: Vector3i) -> void:
	# Vanilla ignores extra root tags; Mi Mod can read this custom entrance payload.
	_nbt_u8(out,10); _nbt_string(out,"mi_mod")
	_nbt_tag_int(out,"format_version",1)
	_nbt_list_header(out,"doors",10,doors.size())
	for door in doors:
		_nbt_tag_string(out,"side",str(door.get("side","north")))
		var p: Array=door.get("pos",[0,0,0])
		_nbt_list_header(out,"pos",3,3)
		_nbt_i32(out,int(p[0])-origin.x); _nbt_i32(out,int(p[1])-origin.y); _nbt_i32(out,int(p[2])-origin.z)
		_nbt_tag_int(out,"width",int(door.get("width",3)))
		_nbt_tag_int(out,"height",int(door.get("height",3)))
		var marked: Array = door.get("blocks", [])
		if not marked.is_empty():
			_nbt_list_header(out,"blocks",11,marked.size())
			for raw_pos in marked:
				_nbt_i32(out,3)
				_nbt_i32(out,int(raw_pos[0])-origin.x)
				_nbt_i32(out,floori(float(raw_pos[1])/2.0)-origin.y)
				_nbt_i32(out,int(raw_pos[2])-origin.z)
		_nbt_u8(out,0)
	_nbt_u8(out,0)

func _nbt_u8(out: PackedByteArray,value: int) -> void:
	out.append(value & 255)

func _nbt_u16(out: PackedByteArray,value: int) -> void:
	out.append((value>>8)&255); out.append(value&255)

func _nbt_i32(out: PackedByteArray,value: int) -> void:
	out.append((value>>24)&255); out.append((value>>16)&255); out.append((value>>8)&255); out.append(value&255)

func _nbt_string(out: PackedByteArray,value: String) -> void:
	var bytes:=value.to_utf8_buffer()
	_nbt_u16(out,bytes.size())
	out.append_array(bytes)

func _nbt_tag_int(out: PackedByteArray,name: String,value: int) -> void:
	_nbt_u8(out,3); _nbt_string(out,name); _nbt_i32(out,value)

func _nbt_tag_string(out: PackedByteArray,name: String,value: String) -> void:
	_nbt_u8(out,8); _nbt_string(out,name); _nbt_string(out,value)

func _nbt_list_header(out: PackedByteArray,name: String,element_type: int,count: int) -> void:
	_nbt_u8(out,9); _nbt_string(out,name); _nbt_u8(out,element_type); _nbt_i32(out,count)

func _position_text(pos: Vector3i) -> String:
	return "(%d, %d, %d)" % [pos.x,pos.y,pos.z]


func _open_template_manager() -> void:
	var window := Window.new()
	window.title = "Plantillas de habitaciones"
	window.size = Vector2i(360, 480) if OS.has_feature("mobile") else Vector2i(560, 480)
	window.min_size = Vector2i(300, 320) if OS.has_feature("mobile") else Vector2i(340, 320)
	window.unresizable = false
	window.min_size = Vector2i(380, 360) if not OS.has_feature("mobile") else Vector2i(300, 320)
	add_child(window)
	window.close_requested.connect(func() -> void: window.queue_free())
	window.unresizable = not interface_resize_enabled
	var margin := MarginContainer.new()
	margin.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	margin.add_theme_constant_override("margin_left", 12)
	margin.add_theme_constant_override("margin_right", 12)
	margin.add_theme_constant_override("margin_top", 12)
	margin.add_theme_constant_override("margin_bottom", 12)
	window.add_child(margin)
	var column := VBoxContainer.new()
	column.add_theme_constant_override("separation", 8)
	margin.add_child(column)
	var note := Label.new()
	note.text = "Plantillas incluidas y plantillas propias. Puedes aplicar, guardar una nueva, sobrescribir, renombrar o eliminar."
	note.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	column.add_child(note)
	var list := ItemList.new()
	list.name = "TemplateList"
	list.size_flags_vertical = Control.SIZE_EXPAND_FILL
	list.select_mode = ItemList.SELECT_SINGLE
	column.add_child(list)
	list.item_selected.connect(func(index: int) -> void: _show_template_preview(str(list.get_item_metadata(index))))
	_refresh_template_list(list)
	var buttons := FlowContainer.new()
	buttons.add_theme_constant_override("h_separation", 6)
	buttons.add_theme_constant_override("v_separation", 6)
	column.add_child(buttons)
	_add_action_button(buttons, "Aplicar", func() -> void: _apply_selected_template(list))
	_add_action_button(buttons, "Crear desde sala", func() -> void: _prompt_template_name("create", "", list))
	_add_action_button(buttons, "Actualizar", func() -> void: _update_selected_template(list))
	_add_action_button(buttons, "Renombrar", func() -> void: _prompt_template_name("rename", _selected_template_id(list), list))
	_add_action_button(buttons, "Eliminar", func() -> void: _delete_selected_template(list))
	# Use the native window borders for resizing and moving.
	window.popup_centered()

func _refresh_template_list(list: ItemList) -> void:
	list.clear()
	for item in template_store.load_all():
		var suffix := "  ·  incluida" if bool(item.get("built_in", false)) else "  ·  propia"
		var index := list.add_item(str(item.get("name", "Plantilla")) + suffix)
		list.set_item_metadata(index, str(item.get("id", "")))

func _show_template_preview(template_id: String) -> void:
	for item in template_store.load_all():
		if str(item.get("id", "")) == template_id:
			_open_template_preview(str(item.get("name", "Plantilla")), item.get("data", {}))
			return

func _open_template_preview(template_name: String, data: Dictionary) -> void:
	var preview_window := Window.new()
	preview_window.title = "Vista previa · " + template_name
	preview_window.size = Vector2i(420, 460) if OS.has_feature("mobile") else Vector2i(760, 580)
	preview_window.min_size = Vector2i(340, 380)
	preview_window.transient = true
	preview_window.unresizable = not interface_resize_enabled
	add_child(preview_window)

	var margin := MarginContainer.new()
	margin.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	margin.add_theme_constant_override("margin_left", 12)
	margin.add_theme_constant_override("margin_right", 12)
	margin.add_theme_constant_override("margin_top", 12)
	margin.add_theme_constant_override("margin_bottom", 12)
	preview_window.add_child(margin)
	var column := VBoxContainer.new()
	column.add_theme_constant_override("separation", 8)
	margin.add_child(column)

	var size_data: Array = data.get("size", [8, 4, 8])
	var blocks: Array = data.get("blocks", [])
	var info := Label.new()
	info.text = "%d × %d × %d bloques  ·  %d piezas" % [
		int(size_data[0]) if size_data.size() > 0 else 0,
		int(size_data[1]) if size_data.size() > 1 else 0,
		int(size_data[2]) if size_data.size() > 2 else 0,
		blocks.size()
	]
	info.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	column.add_child(info)

	var preview_container := SubViewportContainer.new()
	preview_container.name = "TemplatePreviewContainer"
	preview_container.custom_minimum_size = Vector2(320, 280)
	preview_container.size_flags_vertical = Control.SIZE_EXPAND_FILL
	preview_container.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	preview_container.stretch = true
	column.add_child(preview_container)
	var preview_viewport := SubViewport.new()
	preview_viewport.name = "TemplatePreviewViewport"
	preview_viewport.size = Vector2i(900, 600)
	preview_viewport.own_world_3d = true
	preview_viewport.transparent_bg = false
	preview_viewport.render_target_update_mode = SubViewport.UPDATE_ALWAYS
	preview_container.add_child(preview_viewport)

	var scene := Node3D.new()
	scene.name = "TemplatePreviewScene"
	preview_viewport.add_child(scene)
	var dimensions := Vector3(
		float(size_data[0]) if size_data.size() > 0 else 8.0,
		float(size_data[1]) if size_data.size() > 1 else 4.0,
		float(size_data[2]) if size_data.size() > 2 else 8.0
	)
	var bounds_min := Vector3.ZERO
	var bounds_max := dimensions
	if not blocks.is_empty():
		bounds_min = Vector3(INF, INF, INF)
		bounds_max = Vector3(-INF, -INF, -INF)
		for record in blocks:
			if record is Dictionary:
				var p: Array = record.get("pos", [])
				if p.size() >= 3:
					var block_id := str(record.get("id", "minecraft:stone"))
					var props: Dictionary = record.get("properties", {})
					var block_height := 1.0
					var y_offset := 0.0
					if _is_slab(block_id):
						var slab_type := str(props.get("type", "bottom"))
						block_height = 1.0 if slab_type == "double" else 0.5
						y_offset = 0.5 if slab_type == "top" else 0.0
					var block_pos := Vector3(float(p[0]), float(p[1]) * 0.5 + y_offset, float(p[2]))
					bounds_min.x = minf(bounds_min.x, block_pos.x)
					bounds_min.y = minf(bounds_min.y, block_pos.y)
					bounds_min.z = minf(bounds_min.z, block_pos.z)
					bounds_max.x = maxf(bounds_max.x, block_pos.x + 1.0)
					bounds_max.y = maxf(bounds_max.y, block_pos.y + block_height)
					bounds_max.z = maxf(bounds_max.z, block_pos.z + 1.0)
	var center := (bounds_min + bounds_max) * 0.5
	var extent := bounds_max - bounds_min
	var largest := maxf(maxf(extent.x, extent.y), extent.z)
	var distance := maxf(largest * 2.0, 10.0)

	var preview_camera := Camera3D.new()
	preview_camera.name = "TemplatePreviewCamera"
	preview_camera.current = true
	preview_camera.fov = 42.0
	scene.add_child(preview_camera)
	preview_camera.position = center + Vector3(distance, distance * 0.82, distance)
	preview_camera.look_at(center, Vector3.UP)

	var key_light := DirectionalLight3D.new()
	key_light.rotation_degrees = Vector3(-52, -35, 0)
	key_light.light_energy = 1.4
	scene.add_child(key_light)
	var fill_light := DirectionalLight3D.new()
	fill_light.rotation_degrees = Vector3(-25, 145, 0)
	fill_light.light_energy = 0.55
	scene.add_child(fill_light)

	var ground := MeshInstance3D.new()
	var ground_mesh := PlaneMesh.new()
	ground_mesh.size = Vector2(maxf(extent.x + 8.0, 12.0), maxf(extent.z + 8.0, 12.0))
	ground.mesh = ground_mesh
	ground.position = Vector3(center.x, bounds_min.y - 0.08, center.z)
	var ground_material := StandardMaterial3D.new()
	ground_material.albedo_color = Color("#343d49")
	ground_material.roughness = 1.0
	ground.material_override = ground_material
	scene.add_child(ground)

	var rendered_blocks := 0
	for block_record in blocks:
		if not (block_record is Dictionary):
			continue
		var pos: Array = block_record.get("pos", [])
		if pos.size() < 3:
			continue
		var block_id := str(block_record.get("id", "minecraft:stone"))
		if block_id in AIR_IDS:
			continue
		var properties: Dictionary = block_record.get("properties", {})
		var block_height := 1.0
		var y_offset := 0.5
		if _is_slab(block_id):
			var slab_type := str(properties.get("type", "bottom"))
			block_height = 1.0 if slab_type == "double" else 0.5
			y_offset = 0.5 if slab_type == "top" else 0.0
		var cube := BoxMesh.new()
		cube.size = Vector3(1.0, block_height, 1.0)
		var block_mesh := MeshInstance3D.new()
		block_mesh.mesh = cube
		block_mesh.position = Vector3(float(pos[0]) + 0.5, float(pos[1]) * 0.5 + y_offset + block_height * 0.5, float(pos[2]) + 0.5)
		block_mesh.material_override = _material_for_block(block_id, false)
		scene.add_child(block_mesh)
		rendered_blocks += 1
	info.text += "  ·  %d visibles" % rendered_blocks

	var close_button := Button.new()
	close_button.text = "Cerrar"
	close_button.custom_minimum_size = Vector2(0, 40)
	close_button.pressed.connect(func() -> void: preview_window.queue_free())
	column.add_child(close_button)
	preview_window.close_requested.connect(func() -> void: preview_window.queue_free())
	preview_window.popup_centered()

func _selected_template_id(list: ItemList) -> String:
	if list.get_selected_items().is_empty():
		return ""
	return str(list.get_item_metadata(list.get_selected_items()[0]))

func _mirror_template_data(source_data: Dictionary) -> Dictionary:
	var data := source_data.duplicate(true)
	var origin_data: Array = data.get("origin", [0, 0, 0])
	var origin := Vector3i(
		int(origin_data[0]) if origin_data.size() > 0 else 0,
		int(origin_data[1]) if origin_data.size() > 1 else 0,
		int(origin_data[2]) if origin_data.size() > 2 else 0
	)
	var source_blocks: Array = data.get("blocks", [])
	var mirrored_blocks: Array = []
	var seen: Dictionary = {}
	for record in source_blocks:
		if not (record is Dictionary):
			continue
		var pos: Array = record.get("pos", [0, 0, 0])
		if pos.size() < 3:
			continue
		var x := int(pos[0])
		var y := int(pos[1])
		var z := int(pos[2])
		var world_x := origin.x + x
		var world_y_half := origin.y * 2 + y
		var world_z := origin.z + z
		for mask in range(8):
			if (mask & 1) != 0 and not bool(mirror_axes.get("X", false)):
				continue
			if (mask & 2) != 0 and not bool(mirror_axes.get("Y", false)):
				continue
			if (mask & 4) != 0 and not bool(mirror_axes.get("Z", false)):
				continue
			var target_x := roundi(mirror_center.x * 2.0 - world_x) - origin.x if (mask & 1) != 0 else x
			var target_y := roundi(mirror_center_y * 2.0 - float(world_y_half)) - origin.y * 2 if (mask & 2) != 0 else y
			var target_z := roundi(mirror_center.y * 2.0 - world_z) - origin.z if (mask & 4) != 0 else z
			var key := "%d:%d:%d" % [target_x, target_y, target_z]
			if seen.has(key):
				continue
			seen[key] = true
			var clone: Dictionary = record.duplicate(true)
			clone["pos"] = [target_x, target_y, target_z]
			var props: Dictionary = clone.get("properties", {}).duplicate(true)
			if (mask & 1) != 0:
				props = _transform_properties(props, "mirror_x")
			if (mask & 4) != 0:
				props = _transform_properties(props, "mirror_z")
			clone["properties"] = props
			mirrored_blocks.append(clone)
	data["blocks"] = mirrored_blocks
	return data

func _apply_selected_template(list: ItemList) -> void:
	var selected_id := _selected_template_id(list)
	if selected_id.is_empty():
		_set_status("Selecciona una plantilla.")
		return
	for item in template_store.load_all():
		if str(item.get("id", "")) == selected_id:
			var temp_path := "user://dungeon_creator/template_apply.mroom"
			var file := FileAccess.open(temp_path, FileAccess.WRITE)
			if file == null:
				_set_status("No se pudo preparar la plantilla.")
				return
			var template_data: Dictionary = item.get("data", {}).duplicate(true)
			if mirror_mode_value != 0:
				template_data = _mirror_template_data(template_data)
			file.store_string(JSON.stringify(template_data))
			file.close()
			_load_room_from_path(ProjectSettings.globalize_path(temp_path))
			_set_status("Plantilla aplicada: " + str(item.get("name", "")))
			return

func _prompt_template_name(action: String, template_id: String, list: ItemList) -> void:
	var dialog := Window.new()
	dialog.title = "Nombre de la plantilla"
	dialog.size = Vector2i(320, 150) if OS.has_feature("mobile") else Vector2i(360, 150)
	add_child(dialog)
	var column := VBoxContainer.new()
	column.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	column.add_theme_constant_override("separation", 8)
	dialog.add_child(column)
	var field := LineEdit.new()
	field.placeholder_text = "Nombre"
	if action == "rename":
		for item in template_store.load_all():
			if str(item.get("id", "")) == template_id:
				field.text = str(item.get("name", ""))
	column.add_child(field)
	var save := Button.new()
	save.text = "Guardar"
	save.custom_minimum_size = Vector2(0, 40)
	column.add_child(save)
	save.pressed.connect(func() -> void:
		var name := field.text.strip_edges()
		if name.is_empty():
			return
		if action == "create":
			template_store.create_template(name, JSON.parse_string(_serialize_room()))
		else:
			for item in template_store.load_all():
				if str(item.get("id", "")) == template_id:
					template_store.update_template(template_id, name, item.get("data", {}))
					break
		_refresh_template_list(list)
		dialog.queue_free()
	)
	dialog.popup_centered()

func _update_selected_template(list: ItemList) -> void:
	var selected_id := _selected_template_id(list)
	if selected_id.is_empty():
		_set_status("Selecciona una plantilla que quieras modificar.")
		return
	var items: Array = template_store.load_all()
	for item in items:
		if str(item.get("id", "")) == selected_id:
			template_store.update_template(selected_id, str(item.get("name", "Plantilla")), JSON.parse_string(_serialize_room()))
			_refresh_template_list(list)
			_set_status("Plantilla actualizada con el contenido de la sala actual.")
			return

func _delete_selected_template(list: ItemList) -> void:
	var selected_id := _selected_template_id(list)
	if selected_id.is_empty():
		return
	template_store.delete_template(selected_id)
	_refresh_template_list(list)
	_set_status("Plantilla eliminada.")

func _open_layer_manager() -> void:
	if layer_window != null and is_instance_valid(layer_window):
		layer_window.popup_centered()
		return
	layer_window = Window.new()
	layer_window.title = "Editor de capas"
	layer_window.size = Vector2i(340, 470) if OS.has_feature("mobile") else Vector2i(420, 470)
	layer_window.min_size = Vector2i(300, 300)
	add_child(layer_window)
	layer_window.unresizable = not interface_resize_enabled
	var margin := MarginContainer.new()
	margin.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	margin.add_theme_constant_override("margin_left", 12)
	margin.add_theme_constant_override("margin_right", 12)
	margin.add_theme_constant_override("margin_top", 12)
	margin.add_theme_constant_override("margin_bottom", 12)
	layer_window.add_child(margin)
	var column := VBoxContainer.new()
	column.add_theme_constant_override("separation", 8)
	margin.add_child(column)
	var active_row := HBoxContainer.new()
	column.add_child(active_row)
	active_row.add_child(_make_layer_label("Capa activa"))
	layers_selector = OptionButton.new()
	layers_selector.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	for layer in layer_names:
		layers_selector.add_item(layer)
	layers_selector.select(maxi(0, layer_names.find(active_layer_name)))
	layers_selector.item_selected.connect(func(index: int) -> void:
		active_layer_name = layers_selector.get_item_text(index)
		_set_status("Construcción en capa: " + active_layer_name)
	)
	active_row.add_child(layers_selector)
	var visibility_title := Label.new()
	visibility_title.text = "Visibilidad"
	column.add_child(visibility_title)
	for layer in layer_names:
		var check := CheckBox.new()
		check.text = layer
		check.button_pressed = bool(layer_visibility.get(layer, true))
		check.toggled.connect(func(visible: bool) -> void: _set_layer_visibility(layer, visible))
		column.add_child(check)
	var actions := FlowContainer.new()
	actions.add_theme_constant_override("h_separation", 6)
	actions.add_theme_constant_override("v_separation", 6)
	column.add_child(actions)
	_add_action_button(actions, "Nueva capa", _prompt_new_layer)
	_add_action_button(actions, "Renombrar", _prompt_rename_layer)
	_add_action_button(actions, "Eliminar", _delete_active_layer)
	_add_action_button(actions, "Asignar selección", _assign_selection_to_active_layer)
	layer_window.close_requested.connect(func() -> void: layer_window.queue_free(); layer_window = null)
	layer_window.popup_centered()

func _make_layer_label(text_value: String) -> Label:
	var label := Label.new()
	label.text = text_value
	return label

func _set_layer_visibility(layer: String, visible: bool) -> void:
	layer_visibility[layer] = visible
	for position in block_nodes.keys():
		var record: Dictionary = placed_blocks.get(position, {})
		if str(record.get("layer", "Decoración")) == layer:
			var body := block_nodes[position] as StaticBody3D
			body.visible = visible
			body.collision_layer = 1 if visible else 0
	_set_status("Capa %s: %s." % [layer, "visible" if visible else "oculta"])

func _assign_selection_to_active_layer() -> void:
	if selected_blocks.is_empty():
		_set_status("Selecciona bloques antes de asignarles una capa.")
		return
	_begin_history_action()
	for position in selected_blocks.keys():
		if placed_blocks.has(position):
			placed_blocks[position]["layer"] = active_layer_name
		_set_layer_visibility(active_layer_name, bool(layer_visibility.get(active_layer_name, true)))
	_commit_history_action()
	_set_status("Selección asignada a " + active_layer_name + ".")

func _prompt_new_layer() -> void:
	_prompt_layer_name("create")

func _prompt_rename_layer() -> void:
	_prompt_layer_name("rename")

func _prompt_layer_name(action: String) -> void:
	var dialog := ConfirmationDialog.new()
	dialog.title = "Nombre de capa"
	var field := LineEdit.new()
	field.placeholder_text = "Nombre de la capa"
	if action == "rename":
		field.text = active_layer_name
	dialog.add_child(field)
	dialog.confirmed.connect(func() -> void:
		var new_name := field.text.strip_edges()
		if new_name.is_empty():
			dialog.queue_free()
			return
		if action == "create":
			if not layer_names.has(new_name):
				layer_names.append(new_name)
				layer_visibility[new_name] = true
				active_layer_name = new_name
		else:
			var old_name := active_layer_name
			if new_name != old_name and not layer_names.has(new_name):
				var index := layer_names.find(old_name)
				if index >= 0:
					layer_names[index] = new_name
				layer_visibility[new_name] = bool(layer_visibility.get(old_name, true))
				layer_visibility.erase(old_name)
				for position in placed_blocks.keys():
					if str(placed_blocks[position].get("layer", "")) == old_name:
						placed_blocks[position]["layer"] = new_name
				active_layer_name = new_name
		dialog.queue_free()
		if layer_window != null and is_instance_valid(layer_window):
			layer_window.queue_free()
			layer_window = null
		_open_layer_manager()
		_refresh_layer_visibility()
	)
	add_child(dialog)
	dialog.popup_centered(Vector2i(360, 150))

func _delete_active_layer() -> void:
	if active_layer_name in ["Suelo", "Paredes", "Techo", "Decoración"]:
		_set_status("Las capas base no se pueden eliminar; puedes ocultarlas.")
		return
	var old_layer := active_layer_name
	for position in placed_blocks.keys():
		if str(placed_blocks[position].get("layer", "")) == old_layer:
			placed_blocks[position]["layer"] = "Decoración"
	layer_names.erase(old_layer)
	layer_visibility.erase(old_layer)
	active_layer_name = "Decoración"
	if layer_window != null and is_instance_valid(layer_window):
		layer_window.queue_free()
		layer_window = null
	_open_layer_manager()
	_refresh_layer_visibility()

func _refresh_layer_visibility() -> void:
	for position in block_nodes.keys():
		var record: Dictionary = placed_blocks.get(position, {})
		var visible := bool(layer_visibility.get(str(record.get("layer", "Decoración")), true))
		var body := block_nodes[position] as StaticBody3D
		body.visible = visible
		body.collision_layer = 1 if visible else 0

func _import_nbt_dialog() -> void:
	_show_file_dialog(FileDialog.FILE_MODE_OPEN_FILE, "Importar estructura de Minecraft", PackedStringArray(["*.nbt ; Minecraft structure NBT"]), _import_nbt_from_path)

func _import_nbt_from_path(path: String) -> void:
	var reader: Variant = NBTReaderScript.new()
	var parsed: Dictionary = reader.parse_file(path)
	if parsed.has("error"):
		_set_status(str(parsed["error"]))
		return
	var root: Dictionary = parsed.get("root", {})
	var palette: Array = root.get("palette", [])
	var blocks: Array = root.get("blocks", [])
	if palette.is_empty() or blocks.is_empty():
		_set_status("El NBT no parece una estructura de Minecraft con palette y blocks.")
		return
	_begin_history_action()
	_clear_room()
	var dimensions: Array = root.get("size", [48, 1, 48])
	var import_offset_x := 0
	var import_offset_z := 0
	if dimensions.size() >= 3:
		# Round the imported footprint up to even dimensions so the complete
		# structure fits the centered integer-block build grid.
		base_width = clampf(ceilf(float(dimensions[0]) / 2.0) * 2.0, 4.0, 256.0)
		base_length = clampf(ceilf(float(dimensions[2]) / 2.0) * 2.0, 4.0, 256.0)
		_update_base_geometry()
		import_offset_x = roundi(BASE_CENTER.x - base_width * 0.5)
		import_offset_z = roundi(BASE_CENTER.y - base_length * 0.5)
	var previous_layer := active_layer_name
	for entry in blocks:
		if not (entry is Dictionary):
			continue
		var position: Array = entry.get("pos", [])
		var state_index := int(entry.get("state", -1))
		if position.size() < 3 or state_index < 0 or state_index >= palette.size():
			continue
		var state: Dictionary = palette[state_index]
		var block_id := str(state.get("Name", "minecraft:air"))
		if block_id in AIR_IDS:
			continue
		var properties: Dictionary = {}
		var raw_properties: Variant = state.get("Properties", {})
		if raw_properties is Dictionary:
			for key in raw_properties.keys():
				properties[str(key)] = str(raw_properties[key])
		var y_half := int(position[1]) * 2
		if _is_slab(block_id) and str(properties.get("type", "bottom")) == "top":
			y_half += 1
		active_layer_name = "Suelo" if int(position[1]) == 0 else "Decoración"
		_place_block(Vector3i(int(position[0]) + import_offset_x, y_half, int(position[2]) + import_offset_z), block_id, properties)
	active_layer_name = previous_layer
	_commit_history_action()
	_refresh_layer_visibility()
	_set_status("NBT importado: %d/%d bloques colocados. Las entidades y los datos de bloque especiales se omiten." % [placed_blocks.size(), blocks.size()])


func _unhandled_key_input(event: InputEvent) -> void:
	if not (event is InputEventKey): return
	var key := event as InputEventKey
	if not key.pressed or key.echo: return
	var focus := get_viewport().gui_get_focus_owner()
	if focus is LineEdit or focus is TextEdit or focus is SpinBox: return
	if key.keycode == KEY_UP:
		_cycle_catalog_block(-1)
		return
	if key.keycode == KEY_DOWN:
		_cycle_catalog_block(1)
		return
	if key.keycode == KEY_DELETE or key.keycode == KEY_BACKSPACE:
		_delete_block_under_mouse()
		return
	if key.ctrl_pressed:
		match key.keycode:
			KEY_C: _copy_selection()
			KEY_V: _paste_selection_default()
			KEY_D: _clone_selection()
			KEY_Z: _undo()
			KEY_Y: _redo()
		return
	match key.keycode:
		KEY_1:
			transform_mode = "extend"
			_refresh_selection_visuals()
			_set_status("Modo ESTIRAR · los cuadrados prolongan el patrón en ambos sentidos.")
			return
		KEY_2:
			transform_mode = "move"
			_refresh_selection_visuals()
			_set_status("Modo MOVER · las flechas desplazan la selección en ambos sentidos.")
			return
		KEY_V: _set_tool("select")
		KEY_B: _set_tool("place")
		KEY_M: _set_tool("mass_place")
		KEY_X: _set_tool("erase")
		KEY_T: _set_tool("replace")
		KEY_G: _set_tool("door")
		KEY_R: _rotate_selection()
		KEY_H: _reflect_selection_x()
		KEY_J: _reflect_selection_z()
		KEY_ESCAPE:
			selection_dragging = false
			gizmo_dragging = false
			if selection_rect != null:
				selection_rect.visible = false
			selected_blocks.clear()
			selected_grid_pos = null
			_refresh_selection_visuals()
			_set_tool("select")
