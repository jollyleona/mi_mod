extends Control

const APP_VERSION := "0.8.11"
const REPOSITORY_URL := "https://github.com/jollyleona/mi_mod"
const PROJECT_ROOT := "user://dungeon_creator/projects"
const PROJECT_INDEX := "user://dungeon_creator/projects/index.json"
const EMPTY_ROOM := {"format":"mi_mod_room","format_version":1,"application_version":APP_VERSION,"minecraft":"java","minecraft_version":"1.21.1","coordinate_unit":"block","slab_y_unit":"half_block","origin":[0,0,0],"size":[1,1,1],"base":[48,48],"layers":["Suelo","Paredes","Techo","Decoración"],"blocks":[],"doors":[]}

var projects: Array[Dictionary] = []
var custom_groups: Array[String] = ["Sin grupo", "Mazmorras", "Pruebas"]
var selected_group := "Todos"
var favorites_only := false
var project_list: Container
var project_scroll: ScrollContainer
var sort_option: OptionButton
var list_view_button: Button
var grid_view_button: Button
var display_mode := "grid"
var sort_mode := "recent"
var group_filter: OptionButton
var search_field: LineEdit
var count_label: Label

func _ready() -> void:
	if OS.get_name() == "Windows":
		get_window().content_scale_factor = 0.88
	_load_project_store()
	_build_home()
	get_viewport().size_changed.connect(_refresh_layout)

func _load_project_store() -> void:
	var root := DirAccess.open("user://")
	if root != null:
		root.make_dir_recursive("dungeon_creator/projects")
	if not FileAccess.file_exists(PROJECT_INDEX):
		projects = []
		custom_groups = ["Sin grupo", "Mazmorras", "Pruebas"]
		_create_project_record("Mi primera mazmorra", [], "Mazmorras", false)
		_save_project_store()
		return
	var parsed: Variant = JSON.parse_string(FileAccess.get_file_as_string(PROJECT_INDEX))
	if parsed is Dictionary:
		display_mode = str(parsed.get("display_mode", "grid")) if str(parsed.get("display_mode", "grid")) in ["grid", "list"] else "grid"
		sort_mode = str(parsed.get("sort_mode", "recent"))
		for item in parsed.get("projects", []):
			if item is Dictionary:
				projects.append(item)
		for group in parsed.get("groups", ["Sin grupo"]):
			if not custom_groups.has(str(group)):
				custom_groups.append(str(group))
	if custom_groups.is_empty():
		custom_groups = ["Sin grupo"]

func _save_project_store() -> void:
	var root := DirAccess.open("user://")
	if root != null:
		root.make_dir_recursive("dungeon_creator/projects")
	var file := FileAccess.open(PROJECT_INDEX, FileAccess.WRITE)
	if file == null:
		push_error("No se pudo guardar la biblioteca de proyectos.")
		return
	file.store_string(JSON.stringify({"projects":projects,"groups":custom_groups,"display_mode":display_mode,"sort_mode":sort_mode},"\t"))
	file.close()

func _build_home() -> void:
	var background := ColorRect.new()
	background.color = Color("#111722")
	background.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	background.mouse_filter = Control.MOUSE_FILTER_IGNORE
	add_child(background)

	var margin := MarginContainer.new()
	margin.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	margin.add_theme_constant_override("margin_left", 12 if OS.has_feature("mobile") else 20)
	margin.add_theme_constant_override("margin_right", 12 if OS.has_feature("mobile") else 20)
	margin.add_theme_constant_override("margin_top", 10 if OS.has_feature("mobile") else 16)
	margin.add_theme_constant_override("margin_bottom", 10 if OS.has_feature("mobile") else 16)
	add_child(margin)
	var root := VBoxContainer.new()
	root.add_theme_constant_override("separation", 8 if OS.has_feature("mobile") else 11)
	margin.add_child(root)

	var top := HBoxContainer.new()
	root.add_child(top)
	var brand := VBoxContainer.new()
	brand.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	top.add_child(brand)
	var title := Label.new()
	title.text = "MI MOD STUDIO"
	title.add_theme_font_size_override("font_size", 23 if OS.has_feature("mobile") else 25)
	title.add_theme_color_override("font_color", Color("#f4f7fb"))
	brand.add_child(title)
	var subtitle := Label.new()
	subtitle.text = "Tus habitaciones, plantillas y proyectos de Minecraft"
	subtitle.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	subtitle.add_theme_font_size_override("font_size", 11)
	subtitle.add_theme_color_override("font_color", Color("#9eafc4"))
	brand.add_child(subtitle)
	var version := Label.new()
	version.text = "v" + APP_VERSION
	version.add_theme_color_override("font_color", Color("#91a4bc"))
	top.add_child(version)

	var actions := HBoxContainer.new()
	root.add_child(actions)
	var create_button := Button.new()
	create_button.text = "+ Nuevo proyecto"
	create_button.custom_minimum_size = Vector2(0, 38 if OS.has_feature("mobile") else 36)
	create_button.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	create_button.pressed.connect(_prompt_create_project)
	actions.add_child(create_button)
	var groups_button := Button.new()
	groups_button.text = "Grupos"
	groups_button.custom_minimum_size = Vector2(82, 36)
	groups_button.pressed.connect(_manage_groups)
	actions.add_child(groups_button)

	var filters := HBoxContainer.new()
	filters.add_theme_constant_override("separation", 7)
	root.add_child(filters)
	search_field = LineEdit.new()
	search_field.placeholder_text = "Buscar proyectos o etiquetas…"
	search_field.clear_button_enabled = true
	search_field.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	search_field.custom_minimum_size.y = 34
	search_field.text_changed.connect(func(_value: String) -> void: _refresh_projects())
	filters.add_child(search_field)
	group_filter = OptionButton.new()
	group_filter.custom_minimum_size = Vector2(108, 34)
	group_filter.add_item("Todos")
	for group in custom_groups:
		group_filter.add_item(group)
	group_filter.item_selected.connect(func(index: int) -> void:
		selected_group = group_filter.get_item_text(index)
		_refresh_projects()
	)
	filters.add_child(group_filter)
	var favorites_button := Button.new()
	favorites_button.text = "☆"
	favorites_button.tooltip_text = "Mostrar solo favoritos"
	favorites_button.toggle_mode = true
	favorites_button.custom_minimum_size = Vector2(38, 34)
	favorites_button.toggled.connect(func(active: bool) -> void:
		favorites_only = active
		favorites_button.text = "★" if active else "☆"
		_refresh_projects()
	)
	filters.add_child(favorites_button)

	var organization := HBoxContainer.new()
	organization.add_theme_constant_override("separation", 6)
	root.add_child(organization)
	count_label = Label.new()
	count_label.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	count_label.add_theme_font_size_override("font_size", 10)
	count_label.add_theme_color_override("font_color", Color("#9eafc4"))
	organization.add_child(count_label)
	sort_option = OptionButton.new()
	sort_option.custom_minimum_size = Vector2(150, 32)
	sort_option.add_item("Modificación reciente", 0)
	sort_option.add_item("Nombre A–Z", 1)
	sort_option.add_item("Nombre Z–A", 2)
	sort_option.add_item("Más antiguos", 3)
	sort_option.add_item("Más bloques", 4)
	var sort_ids := {"recent":0,"name_asc":1,"name_desc":2,"oldest":3,"blocks":4}
	for i in range(sort_option.item_count):
		if sort_option.get_item_id(i) == int(sort_ids.get(sort_mode, 0)):
			sort_option.select(i)
	sort_option.item_selected.connect(func(index: int) -> void:
		sort_mode = ["recent", "name_asc", "name_desc", "oldest", "blocks"][sort_option.get_item_id(index)]
		_save_project_store()
		_refresh_projects()
	)
	organization.add_child(sort_option)
	list_view_button = Button.new()
	list_view_button.text = "☰"
	list_view_button.tooltip_text = "Vista de lista"
	list_view_button.toggle_mode = true
	list_view_button.custom_minimum_size = Vector2(36, 32)
	list_view_button.pressed.connect(func() -> void: _set_display_mode("list"))
	organization.add_child(list_view_button)
	grid_view_button = Button.new()
	grid_view_button.text = "▦"
	grid_view_button.tooltip_text = "Vista de cuadrícula con imágenes"
	grid_view_button.toggle_mode = true
	grid_view_button.custom_minimum_size = Vector2(36, 32)
	grid_view_button.pressed.connect(func() -> void: _set_display_mode("grid"))
	organization.add_child(grid_view_button)

	project_scroll = ScrollContainer.new()
	project_scroll.size_flags_vertical = Control.SIZE_EXPAND_FILL
	project_scroll.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	project_scroll.horizontal_scroll_mode = ScrollContainer.SCROLL_MODE_DISABLED
	root.add_child(project_scroll)
	_rebuild_project_container()

	var footer := HBoxContainer.new()
	root.add_child(footer)
	var footer_label := Label.new()
	footer_label.text = "MI MOD STUDIO  ·  GODOT 4.7.2  ·  ANDROID / WINDOWS"
	footer_label.add_theme_font_size_override("font_size", 9)
	footer_label.add_theme_color_override("font_color", Color("#74869d"))
	footer_label.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	footer.add_child(footer_label)
	var github := Button.new()
	github.text = "GitHub ↗"
	github.flat = true
	github.custom_minimum_size = Vector2(68, 26)
	github.add_theme_font_size_override("font_size", 9)
	github.pressed.connect(func() -> void: OS.shell_open(REPOSITORY_URL))
	footer.add_child(github)
	_refresh_projects()
	_refresh_layout()

func _refresh_layout() -> void:
	if project_list == null:
		return
	var width := get_viewport_rect().size.x
	var mobile := OS.has_feature("mobile")
	group_filter.custom_minimum_size = Vector2(94 if mobile and width < 520 else 140, 34)
	sort_option.custom_minimum_size = Vector2(126 if mobile and width < 520 else 158, 32)
	if project_list is GridContainer:
		(project_list as GridContainer).columns = clampi(int(width / (250.0 if mobile else 310.0)), 1, 4)
		project_list.custom_minimum_size.x = maxf(0.0, width - 18.0)

func _set_display_mode(mode: String) -> void:
	if mode not in ["list", "grid"] or display_mode == mode:
		return
	display_mode = mode
	_save_project_store()
	_rebuild_project_container()
	_refresh_projects()

func _rebuild_project_container() -> void:
	if project_scroll == null:
		return
	if project_list != null:
		project_scroll.remove_child(project_list)
		project_list.queue_free()
	if display_mode == "grid":
		var grid := GridContainer.new()
		grid.add_theme_constant_override("h_separation", 12)
		grid.add_theme_constant_override("v_separation", 12)
		project_list = grid
	else:
		var list := VBoxContainer.new()
		list.add_theme_constant_override("separation", 7)
		project_list = list
	project_list.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	project_list.size_flags_vertical = Control.SIZE_EXPAND_FILL
	project_scroll.add_child(project_list)
	list_view_button.button_pressed = display_mode == "list"
	grid_view_button.button_pressed = display_mode == "grid"
	_refresh_layout()

func _refresh_projects() -> void:
	if project_list == null:
		return
	for child in project_list.get_children():
		child.queue_free()
	var query := search_field.text.strip_edges().to_lower() if search_field != null else ""
	var shown := 0
	var sorted := projects.duplicate(true)
	sorted.sort_custom(func(a: Dictionary, b: Dictionary) -> bool:
		var favorite_a := bool(a.get("favorite", false))
		var favorite_b := bool(b.get("favorite", false))
		if favorite_a != favorite_b:
			return favorite_a
		match sort_mode:
			"name_asc": return str(a.get("name", "")).to_lower() < str(b.get("name", "")).to_lower()
			"name_desc": return str(a.get("name", "")).to_lower() > str(b.get("name", "")).to_lower()
			"oldest": return int(a.get("updated", 0)) < int(b.get("updated", 0))
			"blocks": return _project_block_count(a) > _project_block_count(b)
			_: return int(a.get("updated", 0)) > int(b.get("updated", 0))
	)
	for project in sorted:
		var group := str(project.get("group", "Sin grupo"))
		if selected_group != "Todos" and selected_group != group:
			continue
		if favorites_only and not bool(project.get("favorite", false)):
			continue
		var tags: Array = project.get("tags", [])
		var haystack := (str(project.get("name", "")) + " " + group + " " + " ".join(PackedStringArray(tags))).to_lower()
		if not query.is_empty() and not haystack.contains(query):
			continue
		project_list.add_child(_project_card(project))
		shown += 1
	count_label.text = "%d proyecto(s) · %d favorito(s) · %d grupo(s)" % [shown, _favorite_count(), maxi(0, custom_groups.size() - 1)]
	if shown == 0:
		var empty := Label.new()
		empty.text = "No hay proyectos en este filtro. Crea uno nuevo o cambia el grupo seleccionado."
		empty.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
		empty.add_theme_color_override("font_color", Color("#bdc9d8"))
		project_list.add_child(empty)

func _project_block_count(project: Dictionary) -> int:
	var path := str(project.get("file", ""))
	if not FileAccess.file_exists(path):
		return 0
	var data: Variant = JSON.parse_string(FileAccess.get_file_as_string(path))
	return data.get("blocks", []).size() if data is Dictionary else 0

func _project_preview(project: Dictionary, preview_size: Vector2) -> Control:
	var container := SubViewportContainer.new()
	container.custom_minimum_size = preview_size
	container.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	container.stretch = true
	container.mouse_filter = Control.MOUSE_FILTER_IGNORE
	var viewport := SubViewport.new()
	viewport.size = Vector2i(420, 220)
	viewport.own_world_3d = true
	viewport.transparent_bg = false
	viewport.render_target_update_mode = SubViewport.UPDATE_ALWAYS
	container.add_child(viewport)
	var scene := Node3D.new()
	viewport.add_child(scene)
	var environment_node := WorldEnvironment.new()
	var environment := Environment.new()
	environment.background_mode = Environment.BG_COLOR
	environment.background_color = Color("#101722")
	environment.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
	environment.ambient_light_color = Color("#c4d2e6")
	environment.ambient_light_energy = 0.8
	environment_node.environment = environment
	scene.add_child(environment_node)
	var light := DirectionalLight3D.new()
	light.rotation_degrees = Vector3(-48, -32, 0)
	light.light_energy = 1.25
	scene.add_child(light)
	var path := str(project.get("file", ""))
	var parsed: Variant = JSON.parse_string(FileAccess.get_file_as_string(path)) if FileAccess.file_exists(path) else {}
	var blocks: Array = parsed.get("blocks", []) if parsed is Dictionary else []
	var minimum := Vector3(0, 0, 0)
	var maximum := Vector3(1, 1, 1)
	if not blocks.is_empty():
		minimum = Vector3(INF, INF, INF)
		maximum = Vector3(-INF, -INF, -INF)
		for index in range(mini(blocks.size(), 120)):
			var row: Dictionary = blocks[index]
			var pos: Array = row.get("pos", [0, 0, 0])
			var point := Vector3(float(pos[0]), float(pos[1]) * 0.5, float(pos[2]))
			minimum = minimum.min(point)
			maximum = maximum.max(point + Vector3(1, 0.5, 1))
		for index in range(mini(blocks.size(), 120)):
			var row: Dictionary = blocks[index]
			var pos: Array = row.get("pos", [0, 0, 0])
			var point := Vector3(float(pos[0]), float(pos[1]) * 0.5, float(pos[2]))
			var mesh_instance := MeshInstance3D.new()
			var mesh := BoxMesh.new()
			mesh.size = Vector3(0.98, 0.49 if int(pos[1]) % 2 != 0 else 0.98, 0.98)
			mesh_instance.mesh = mesh
			var material := StandardMaterial3D.new()
			var hue := float(abs(str(row.get("id", "stone")).hash()) % 1000) / 1000.0
			material.albedo_color = Color.from_hsv(hue, 0.34, 0.86)
			material.roughness = 0.9
			mesh_instance.material_override = material
			mesh_instance.position = point + Vector3(0.5, 0.25, 0.5)
			scene.add_child(mesh_instance)
	var center := (minimum + maximum) * 0.5
	var span := maxf(maximum.x - minimum.x, maxf(maximum.y - minimum.y, maximum.z - minimum.z))
	var camera := Camera3D.new()
	camera.position = center + Vector3(span * 1.65 + 2.0, span * 1.25 + 2.0, span * 1.65 + 2.0)
	camera.look_at(center, Vector3.UP)
	camera.current = true
	scene.add_child(camera)
	return container

func _project_card(project: Dictionary) -> PanelContainer:
	var card := PanelContainer.new()
	card.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	card.add_theme_stylebox_override("panel", _panel_style("#1b2431", "#34465b"))
	if display_mode == "grid":
		var content := VBoxContainer.new()
		content.add_theme_constant_override("separation", 6)
		card.add_child(content)
		content.add_child(_project_preview(project, Vector2(0, 132)))
		var header := HBoxContainer.new()
		content.add_child(header)
		var heading := Label.new()
		heading.text = str(project.get("name", "Proyecto"))
		heading.size_flags_horizontal = Control.SIZE_EXPAND_FILL
		heading.add_theme_font_size_override("font_size", 15)
		heading.add_theme_color_override("font_color", Color("#f5f7fa"))
		heading.clip_text = true
		heading.text_overrun_behavior = TextServer.OVERRUN_TRIM_ELLIPSIS
		header.add_child(heading)
		var favorite := Button.new()
		favorite.text = "★" if bool(project.get("favorite", false)) else "☆"
		favorite.flat = true
		favorite.custom_minimum_size = Vector2(30, 28)
		favorite.pressed.connect(func() -> void: _toggle_favorite(str(project.get("id", ""))))
		header.add_child(favorite)
		var tags: Array = project.get("tags", [])
		var metadata := Label.new()
		metadata.text = "%s  ·  %d bloques  ·  %s" % [str(project.get("group", "Sin grupo")), _project_block_count(project), ", ".join(PackedStringArray(tags)) if not tags.is_empty() else "Sin etiquetas"]
		metadata.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
		metadata.add_theme_font_size_override("font_size", 10)
		metadata.add_theme_color_override("font_color", Color("#9eb0c4"))
		content.add_child(metadata)
		var actions := HBoxContainer.new()
		content.add_child(actions)
		_add_project_actions(project, actions, true)
	else:
		var row := HBoxContainer.new()
		row.add_theme_constant_override("separation", 10)
		card.add_child(row)
		row.add_child(_project_preview(project, Vector2(112, 76)))
		var details := VBoxContainer.new()
		details.size_flags_horizontal = Control.SIZE_EXPAND_FILL
		details.add_theme_constant_override("separation", 3)
		row.add_child(details)
		var heading := Label.new()
		heading.text = str(project.get("name", "Proyecto"))
		heading.add_theme_font_size_override("font_size", 14)
		heading.add_theme_color_override("font_color", Color("#f5f7fa"))
		details.add_child(heading)
		var tags: Array = project.get("tags", [])
		var metadata := Label.new()
		metadata.text = "%s  ·  %d bloques  ·  %s" % [str(project.get("group", "Sin grupo")), _project_block_count(project), ", ".join(PackedStringArray(tags)) if not tags.is_empty() else "Sin etiquetas"]
		metadata.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
		metadata.add_theme_font_size_override("font_size", 10)
		metadata.add_theme_color_override("font_color", Color("#9eb0c4"))
		details.add_child(metadata)
		var actions := VBoxContainer.new()
		actions.add_theme_constant_override("separation", 3)
		row.add_child(actions)
		_add_project_actions(project, actions, false)
	return card

func _add_project_actions(project: Dictionary, actions: Container, grid_mode: bool) -> void:
	var open := Button.new()
	open.text = "Abrir"
	open.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	open.custom_minimum_size = Vector2(0, 30)
	open.pressed.connect(func() -> void: _open_project(project))
	actions.add_child(open)
	var edit := Button.new()
	edit.text = "Editar"
	edit.custom_minimum_size = Vector2(62, 30)
	edit.pressed.connect(func() -> void: _edit_project(project))
	actions.add_child(edit)
	var duplicate := Button.new()
	duplicate.text = "Duplicar"
	duplicate.custom_minimum_size = Vector2(70, 30)
	duplicate.pressed.connect(func() -> void: _duplicate_project(project))
	actions.add_child(duplicate)
	var delete := Button.new()
	delete.text = "Eliminar"
	delete.custom_minimum_size = Vector2(70, 30)
	delete.pressed.connect(func() -> void: _confirm_delete_project(project))
	actions.add_child(delete)
func _favorite_count() -> int:
	var total := 0
	for project in projects:
		if bool(project.get("favorite", false)):
			total += 1
	return total

func _create_project_record(project_name: String, tags: Array, group: String, favorite: bool) -> Dictionary:
	var project_id := "project_%d_%d" % [int(Time.get_unix_time_from_system()), projects.size()]
	var path := PROJECT_ROOT.path_join(project_id + ".mroom")
	var file := FileAccess.open(path, FileAccess.WRITE)
	if file != null:
		file.store_string(JSON.stringify(EMPTY_ROOM, "\t"))
		file.close()
	var record := {"id":project_id,"name":project_name,"file":path,"tags":tags.duplicate(),"group":group,"favorite":favorite,"updated":int(Time.get_unix_time_from_system())}
	projects.append(record)
	return record

func _prompt_create_project() -> void:
	_show_project_form("Nuevo proyecto", "", [], "Sin grupo", "create")

func _show_project_form(title_text: String, initial_name: String, initial_tags: Array, initial_group: String, mode: String, project_id: String = "") -> void:
	var dialog := Window.new()
	dialog.title = title_text
	dialog.size = Vector2i(420, 270)
	dialog.min_size = Vector2i(320, 250)
	add_child(dialog)
	var margin := MarginContainer.new()
	margin.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	margin.add_theme_constant_override("margin_left", 12)
	margin.add_theme_constant_override("margin_right", 12)
	margin.add_theme_constant_override("margin_top", 12)
	margin.add_theme_constant_override("margin_bottom", 12)
	dialog.add_child(margin)
	var column := VBoxContainer.new()
	column.add_theme_constant_override("separation", 9)
	margin.add_child(column)
	var name_field := LineEdit.new()
	name_field.placeholder_text = "Nombre del proyecto"
	name_field.text = initial_name
	column.add_child(name_field)
	var tags_field := LineEdit.new()
	tags_field.placeholder_text = "Etiquetas separadas por comas"
	tags_field.text = ", ".join(PackedStringArray(initial_tags))
	column.add_child(tags_field)
	var group_label := Label.new()
	group_label.text = "Grupo personalizado"
	column.add_child(group_label)
	var group_option := OptionButton.new()
	group_option.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	for group in custom_groups:
		group_option.add_item(group)
	var group_index := maxi(0, custom_groups.find(initial_group))
	group_option.select(group_index)
	column.add_child(group_option)
	var save := Button.new()
	save.text = "Guardar"
	save.custom_minimum_size = Vector2(0, 42)
	column.add_child(save)
	save.pressed.connect(func() -> void:
		var name := name_field.text.strip_edges()
		if name.is_empty():
			return
		var tags: Array = []
		for raw_tag in tags_field.text.split(","):
			var tag := raw_tag.strip_edges()
			if not tag.is_empty() and not tags.has(tag):
				tags.append(tag)
		var group := group_option.get_item_text(group_option.selected)
		if mode == "create":
			_create_project_record(name, tags, group, false)
		else:
			for project in projects:
				if str(project.get("id", "")) == project_id:
					project["name"] = name
					project["tags"] = tags
					project["group"] = group
					project["updated"] = int(Time.get_unix_time_from_system())
					break
		_save_project_store()
		_refresh_projects()
		dialog.queue_free()
	)
	dialog.popup_centered()

func _edit_project(project: Dictionary) -> void:
	_show_project_form("Editar proyecto", str(project.get("name", "")), project.get("tags", []), str(project.get("group", "Sin grupo")), "edit", str(project.get("id", "")))

func _open_project(project: Dictionary) -> void:
	var path := str(project.get("file", ""))
	if not FileAccess.file_exists(path):
		var file := FileAccess.open(path, FileAccess.WRITE)
		if file != null:
			file.store_string(JSON.stringify(EMPTY_ROOM, "\t"))
			file.close()
	get_tree().root.set_meta("active_project_path", path)
	get_tree().root.set_meta("active_project_name", str(project.get("name", "Proyecto")))
	get_tree().change_scene_to_file("res://scenes/main.tscn")

func _toggle_favorite(project_id: String) -> void:
	for project in projects:
		if str(project.get("id", "")) == project_id:
			project["favorite"] = not bool(project.get("favorite", false))
			project["updated"] = int(Time.get_unix_time_from_system())
			break
	_save_project_store()
	_refresh_projects()

func _duplicate_project(project: Dictionary) -> void:
	var source_path := str(project.get("file", ""))
	var source_text := FileAccess.get_file_as_string(source_path) if FileAccess.file_exists(source_path) else JSON.stringify(EMPTY_ROOM)
	var copy_name := str(project.get("name", "Proyecto")) + " (copia)"
	var copy := _create_project_record(copy_name, project.get("tags", []), str(project.get("group", "Sin grupo")), false)
	var destination := FileAccess.open(str(copy.get("file", "")), FileAccess.WRITE)
	if destination != null:
		destination.store_string(source_text)
		destination.close()
	_save_project_store()
	_refresh_projects()

func _confirm_delete_project(project: Dictionary) -> void:
	var dialog := ConfirmationDialog.new()
	dialog.title = "Eliminar proyecto"
	dialog.dialog_text = "¿Eliminar «%s» y su archivo de habitación?" % str(project.get("name", "Proyecto"))
	dialog.confirmed.connect(func() -> void:
		var path := str(project.get("file", ""))
		if FileAccess.file_exists(path):
			DirAccess.remove_absolute(ProjectSettings.globalize_path(path))
		for i in range(projects.size()):
			if str(projects[i].get("id", "")) == str(project.get("id", "")):
				projects.remove_at(i)
				break
		_save_project_store()
		_refresh_projects()
		dialog.queue_free()
	)
	add_child(dialog)
	dialog.popup_centered(Vector2i(400, 180))

func _manage_groups() -> void:
	var dialog := Window.new()
	dialog.title = "Grupos de proyectos"
	dialog.size = Vector2i(380, 360)
	add_child(dialog)
	var column := VBoxContainer.new()
	column.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	column.add_theme_constant_override("separation", 8)
	dialog.add_child(column)
	var list := ItemList.new()
	list.size_flags_vertical = Control.SIZE_EXPAND_FILL
	for group in custom_groups:
		list.add_item(group)
	column.add_child(list)
	var name_field := LineEdit.new()
	name_field.placeholder_text = "Nombre del nuevo grupo"
	column.add_child(name_field)
	var actions := HBoxContainer.new()
	column.add_child(actions)
	var add := Button.new()
	add.text = "Crear grupo"
	add.pressed.connect(func() -> void:
		var name := name_field.text.strip_edges()
		if not name.is_empty() and not custom_groups.has(name):
			custom_groups.append(name)
			_save_project_store()
			_refresh_group_filter()
			list.add_item(name)
			name_field.clear()
	)
	actions.add_child(add)
	var delete := Button.new()
	delete.text = "Eliminar seleccionado"
	delete.pressed.connect(func() -> void:
		if list.get_selected_items().is_empty():
			return
		var index := list.get_selected_items()[0]
		var name := list.get_item_text(index)
		if name == "Sin grupo":
			return
		custom_groups.erase(name)
		for project in projects:
			if str(project.get("group", "")) == name:
				project["group"] = "Sin grupo"
		_save_project_store()
		_refresh_group_filter()
		list.remove_item(index)
		_refresh_projects()
	)
	actions.add_child(delete)
	dialog.popup_centered()

func _refresh_group_filter() -> void:
	if group_filter == null:
		return
	group_filter.clear()
	group_filter.add_item("Todos")
	for group in custom_groups:
		group_filter.add_item(group)
	var index := 0
	for i in range(group_filter.item_count):
		if group_filter.get_item_text(i) == selected_group:
			index = i
			break
	group_filter.select(index)

func _panel_style(fill: String, border: String) -> StyleBoxFlat:
	var style := StyleBoxFlat.new()
	style.bg_color = Color(fill)
	style.border_color = Color(border)
	style.set_border_width_all(1)
	style.corner_radius_top_left = 12
	style.corner_radius_top_right = 12
	style.corner_radius_bottom_left = 12
	style.corner_radius_bottom_right = 12
	style.content_margin_left = 14
	style.content_margin_right = 14
	style.content_margin_top = 12
	style.content_margin_bottom = 12
	return style
