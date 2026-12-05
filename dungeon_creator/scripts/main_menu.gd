extends Control

const APP_VERSION := "0.8.4"
const REPOSITORY_URL := "https://github.com/jollyleona/mi_mod"
const PROJECT_ROOT := "user://dungeon_creator/projects"
const PROJECT_INDEX := "user://dungeon_creator/projects/index.json"
const EMPTY_ROOM := {"format":"mi_mod_room","format_version":1,"application_version":APP_VERSION,"minecraft":"java","minecraft_version":"1.21.1","coordinate_unit":"block","slab_y_unit":"half_block","origin":[0,0,0],"size":[1,1,1],"base":[48,48],"layers":["Suelo","Paredes","Techo","Decoración"],"blocks":[],"doors":[]}

var projects: Array[Dictionary] = []
var custom_groups: Array[String] = ["Sin grupo", "Mazmorras", "Pruebas"]
var selected_group := "Todos"
var favorites_only := false
var project_list: VBoxContainer
var group_filter: OptionButton
var search_field: LineEdit
var count_label: Label

func _ready() -> void:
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
	file.store_string(JSON.stringify({"projects":projects,"groups":custom_groups},"\t"))
	file.close()

func _build_home() -> void:
	var background := ColorRect.new()
	background.color = Color("#111722")
	background.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	background.mouse_filter = Control.MOUSE_FILTER_IGNORE
	add_child(background)

	var margin := MarginContainer.new()
	margin.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	margin.add_theme_constant_override("margin_left", 16 if OS.has_feature("mobile") else 28)
	margin.add_theme_constant_override("margin_right", 16 if OS.has_feature("mobile") else 28)
	margin.add_theme_constant_override("margin_top", 12 if OS.has_feature("mobile") else 22)
	margin.add_theme_constant_override("margin_bottom", 12 if OS.has_feature("mobile") else 22)
	add_child(margin)
	var root := VBoxContainer.new()
	root.add_theme_constant_override("separation", 10 if OS.has_feature("mobile") else 16)
	margin.add_child(root)

	var top := HBoxContainer.new()
	root.add_child(top)
	var brand := VBoxContainer.new()
	brand.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	top.add_child(brand)
	var title := Label.new()
	title.text = "MI MOD STUDIO"
	title.add_theme_font_size_override("font_size", 25 if OS.has_feature("mobile") else 30)
	title.add_theme_color_override("font_color", Color("#f4f7fb"))
	brand.add_child(title)
	var subtitle := Label.new()
	subtitle.text = "Tus habitaciones, plantillas y proyectos de Minecraft"
	subtitle.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	subtitle.add_theme_font_size_override("font_size", 12)
	subtitle.add_theme_color_override("font_color", Color("#9eafc4"))
	brand.add_child(subtitle)
	var version := Label.new()
	version.text = "v" + APP_VERSION
	version.add_theme_color_override("font_color", Color("#91a4bc"))
	top.add_child(version)

	var intro := PanelContainer.new()
	intro.add_theme_stylebox_override("panel", _panel_style("#1b2a3c", "#355271"))
	root.add_child(intro)
	var intro_column := VBoxContainer.new()
	intro_column.add_theme_constant_override("separation", 5)
	intro.add_child(intro_column)
	var intro_title := Label.new()
	intro_title.text = "Biblioteca de proyectos"
	intro_title.add_theme_font_size_override("font_size", 20 if OS.has_feature("mobile") else 23)
	intro_title.add_theme_color_override("font_color", Color("#ffffff"))
	intro_column.add_child(intro_title)
	var intro_text := Label.new()
	intro_text.text = "Crea, organiza y continúa tus habitaciones. Usa etiquetas, grupos y favoritos para mantener ordenada tu biblioteca."
	intro_text.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	intro_text.add_theme_color_override("font_color", Color("#c1cede"))
	intro_column.add_child(intro_text)

	var actions := HBoxContainer.new()
	root.add_child(actions)
	var create_button := Button.new()
	create_button.text = "+ Nuevo proyecto"
	create_button.custom_minimum_size = Vector2(0, 44)
	create_button.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	create_button.pressed.connect(_prompt_create_project)
	actions.add_child(create_button)
	var groups_button := Button.new()
	groups_button.text = "Grupos"
	groups_button.custom_minimum_size = Vector2(90, 44)
	groups_button.pressed.connect(_manage_groups)
	actions.add_child(groups_button)

	var filters := HBoxContainer.new()
	filters.add_theme_constant_override("separation", 8)
	root.add_child(filters)
	search_field = LineEdit.new()
	search_field.placeholder_text = "Buscar proyectos o etiquetas…"
	search_field.clear_button_enabled = true
	search_field.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	search_field.text_changed.connect(func(_value: String) -> void: _refresh_projects())
	filters.add_child(search_field)
	group_filter = OptionButton.new()
	group_filter.custom_minimum_size = Vector2(110, 40)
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
	favorites_button.custom_minimum_size = Vector2(46, 40)
	favorites_button.toggled.connect(func(active: bool) -> void:
		favorites_only = active
		favorites_button.text = "★" if active else "☆"
		_refresh_projects()
	)
	filters.add_child(favorites_button)

	count_label = Label.new()
	count_label.add_theme_font_size_override("font_size", 11)
	count_label.add_theme_color_override("font_color", Color("#9eafc4"))
	root.add_child(count_label)
	var scroll := ScrollContainer.new()
	scroll.size_flags_vertical = Control.SIZE_EXPAND_FILL
	scroll.horizontal_scroll_mode = ScrollContainer.SCROLL_MODE_DISABLED
	root.add_child(scroll)
	project_list = VBoxContainer.new()
	project_list.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	project_list.add_theme_constant_override("separation", 10)
	scroll.add_child(project_list)

	var footer := HBoxContainer.new()
	root.add_child(footer)
	var footer_label := Label.new()
	footer_label.text = "MI MOD STUDIO  ·  GODOT 4.7.2  ·  ANDROID / WINDOWS"
	footer_label.add_theme_font_size_override("font_size", 10)
	footer_label.add_theme_color_override("font_color", Color("#74869d"))
	footer_label.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	footer.add_child(footer_label)
	var github := Button.new()
	github.text = "GitHub ↗"
	github.flat = true
	github.custom_minimum_size = Vector2(76, 28)
	github.add_theme_font_size_override("font_size", 10)
	github.pressed.connect(func() -> void: OS.shell_open(REPOSITORY_URL))
	footer.add_child(github)
	_refresh_projects()
	_refresh_layout()

func _refresh_layout() -> void:
	if project_list == null:
		return
	var width := get_viewport_rect().size.x
	var mobile := OS.has_feature("mobile")
	if mobile and width < 520:
		group_filter.custom_minimum_size = Vector2(94, 40)
	else:
		group_filter.custom_minimum_size = Vector2(150, 40)

func _refresh_projects() -> void:
	if project_list == null:
		return
	for child in project_list.get_children():
		child.queue_free()
	var query := search_field.text.strip_edges().to_lower() if search_field != null else ""
	var shown := 0
	var sorted := projects.duplicate(true)
	sorted.sort_custom(func(a: Dictionary, b: Dictionary) -> bool:
		if bool(a.get("favorite", false)) != bool(b.get("favorite", false)):
			return bool(a.get("favorite", false))
		return int(a.get("updated", 0)) > int(b.get("updated", 0))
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

func _project_card(project: Dictionary) -> PanelContainer:
	var card := PanelContainer.new()
	card.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	card.add_theme_stylebox_override("panel", _panel_style("#1b2431", "#34465b"))
	var content := VBoxContainer.new()
	content.add_theme_constant_override("separation", 7)
	card.add_child(content)
	var header := HBoxContainer.new()
	content.add_child(header)
	var heading := Label.new()
	heading.text = str(project.get("name", "Proyecto"))
	heading.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	heading.add_theme_font_size_override("font_size", 18)
	heading.add_theme_color_override("font_color", Color("#f5f7fa"))
	heading.clip_text = true
	heading.text_overrun_behavior = TextServer.OVERRUN_TRIM_ELLIPSIS
	heading.mouse_filter = Control.MOUSE_FILTER_STOP
	heading.gui_input.connect(func(event: InputEvent) -> void:
		if event is InputEventMouseButton and event.pressed and event.button_index == MOUSE_BUTTON_LEFT:
			_open_project(project)
	)
	header.add_child(heading)
	var favorite := Button.new()
	favorite.text = "★" if bool(project.get("favorite", false)) else "☆"
	favorite.flat = true
	favorite.custom_minimum_size = Vector2(38, 34)
	favorite.pressed.connect(func() -> void: _toggle_favorite(str(project.get("id", ""))))
	header.add_child(favorite)
	var tags: Array = project.get("tags", [])
	var metadata := Label.new()
	metadata.text = "Grupo: %s    Etiquetas: %s" % [str(project.get("group", "Sin grupo")), ", ".join(PackedStringArray(tags)) if not tags.is_empty() else "—"]
	metadata.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	metadata.add_theme_font_size_override("font_size", 11)
	metadata.add_theme_color_override("font_color", Color("#9eb0c4"))
	content.add_child(metadata)
	var updated := Label.new()
	updated.text = "Última modificación: " + Time.get_datetime_string_from_unix_time(int(project.get("updated", 0)), true)
	updated.add_theme_font_size_override("font_size", 10)
	updated.add_theme_color_override("font_color", Color("#778ba2"))
	content.add_child(updated)
	var actions := HBoxContainer.new()
	content.add_child(actions)
	var open := Button.new()
	open.text = "Abrir"
	open.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	open.custom_minimum_size = Vector2(0, 40)
	open.pressed.connect(func() -> void: _open_project(project))
	actions.add_child(open)
	var edit := Button.new()
	edit.text = "Editar"
	edit.custom_minimum_size = Vector2(68, 40)
	edit.pressed.connect(func() -> void: _edit_project(project))
	actions.add_child(edit)
	var duplicate := Button.new()
	duplicate.text = "Duplicar"
	duplicate.custom_minimum_size = Vector2(76, 40)
	duplicate.pressed.connect(func() -> void: _duplicate_project(project))
	actions.add_child(duplicate)
	var delete := Button.new()
	delete.text = "Eliminar"
	delete.custom_minimum_size = Vector2(76, 40)
	delete.pressed.connect(func() -> void: _confirm_delete_project(project))
	actions.add_child(delete)
	return card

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
