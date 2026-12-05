extends Control

const APP_VERSION := "0.7.1"
const REPOSITORY_URL := "https://github.com/jollyleona/mi_mod"

func _ready() -> void:
	_build_home()

func _build_home() -> void:
	var background := ColorRect.new()
	background.color = Color("#111722")
	background.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	add_child(background)

	var margin := MarginContainer.new()
	margin.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	margin.add_theme_constant_override("margin_left", 28)
	margin.add_theme_constant_override("margin_right", 28)
	margin.add_theme_constant_override("margin_top", 22)
	margin.add_theme_constant_override("margin_bottom", 22)
	add_child(margin)
	var root := VBoxContainer.new()
	root.add_theme_constant_override("separation", 18)
	margin.add_child(root)

	var top := HBoxContainer.new()
	root.add_child(top)
	var brand := VBoxContainer.new()
	brand.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	top.add_child(brand)
	var title := Label.new()
	title.text = "MI MOD STUDIO"
	title.add_theme_font_size_override("font_size", 28)
	title.add_theme_color_override("font_color", Color("#f4f7fb"))
	brand.add_child(title)
	var subtitle := Label.new()
	subtitle.text = "Tu espacio de creación para Minecraft"
	subtitle.add_theme_font_size_override("font_size", 14)
	subtitle.add_theme_color_override("font_color", Color("#9eafc4"))
	brand.add_child(subtitle)
	var version := Label.new()
	version.text = "VERSIÓN " + APP_VERSION
	version.add_theme_color_override("font_color", Color("#91a4bc"))
	top.add_child(version)

	var welcome := PanelContainer.new()
	welcome.add_theme_stylebox_override("panel", _panel_style("#1b2a3c", "#355271"))
	root.add_child(welcome)
	var welcome_content := VBoxContainer.new()
	welcome_content.add_theme_constant_override("separation", 6)
	welcome.add_child(welcome_content)
	var welcome_title := Label.new()
	welcome_title.text = "Tus proyectos"
	welcome_title.add_theme_font_size_override("font_size", 23)
	welcome_title.add_theme_color_override("font_color", Color("#ffffff"))
	welcome_content.add_child(welcome_title)
	var welcome_text := Label.new()
	welcome_text.text = "Abre un proyecto para continuar trabajando. Puedes volver aquí cuando quieras cambiar de herramienta."
	welcome_text.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	welcome_text.add_theme_color_override("font_color", Color("#c1cede"))
	welcome_content.add_child(welcome_text)

	var projects := GridContainer.new()
	projects.columns = 1 if OS.has_feature("mobile") and size.x < 760 else 2
	projects.size_flags_vertical = Control.SIZE_EXPAND_FILL
	projects.add_theme_constant_override("h_separation", 16)
	projects.add_theme_constant_override("v_separation", 16)
	root.add_child(projects)
	projects.resized.connect(func() -> void:
		projects.columns = 1 if OS.has_feature("mobile") and projects.size.x < 760.0 else 2
	)
	projects.add_child(_project_card(
		"01  ·  EDITOR 3D",
		"Dungeon Creator",
		"Crea habitaciones en 3D con bloques de Minecraft Java 1.21.1. Guarda proyectos .mroom y exporta estructuras NBT.",
		"ABRIR EDITOR",
		_open_dungeon_creator,
		"#183b36"
	))
	projects.add_child(_project_card(
		"02  ·  MOD FABRIC",
		"Mi Mod",
		"Proyecto del mod para Minecraft 1.21.1. Consulta el código, las versiones y el desarrollo en GitHub.",
		"VER PROYECTO",
		_open_mod_repository,
		"#30304b"
	))

	var footer := HBoxContainer.new()
	root.add_child(footer)
	var footer_label := Label.new()
	footer_label.text = "MI MOD STUDIO  ·  GODOT 4.7.2  ·  ANDROID / WINDOWS"
	footer_label.add_theme_font_size_override("font_size", 11)
	footer_label.add_theme_color_override("font_color", Color("#74869d"))
	footer.add_child(footer_label)

func _project_card(kicker: String, project_name: String, description: String, action_text: String, callback: Callable, accent: String) -> PanelContainer:
	var card := PanelContainer.new()
	card.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	card.size_flags_vertical = Control.SIZE_EXPAND_FILL
	card.custom_minimum_size = Vector2(280, 210)
	card.add_theme_stylebox_override("panel", _panel_style("#1b2431", accent))
	var content := VBoxContainer.new()
	content.add_theme_constant_override("separation", 10)
	card.add_child(content)
	var tag := Label.new()
	tag.text = kicker
	tag.add_theme_font_size_override("font_size", 11)
	tag.add_theme_color_override("font_color", Color("#9fb3ca"))
	content.add_child(tag)
	var heading := Label.new()
	heading.text = project_name
	heading.add_theme_font_size_override("font_size", 21)
	heading.add_theme_color_override("font_color", Color("#f5f7fa"))
	content.add_child(heading)
	var detail := Label.new()
	detail.text = description
	detail.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	detail.size_flags_vertical = Control.SIZE_EXPAND_FILL
	detail.add_theme_color_override("font_color", Color("#b7c4d4"))
	content.add_child(detail)
	var button := Button.new()
	button.text = action_text
	button.custom_minimum_size = Vector2(0, 44)
	button.pressed.connect(callback)
	content.add_child(button)
	return card

func _panel_style(fill: String, border: String) -> StyleBoxFlat:
	var style := StyleBoxFlat.new()
	style.bg_color = Color(fill)
	style.border_color = Color(border)
	style.set_border_width_all(1)
	style.corner_radius_top_left = 14
	style.corner_radius_top_right = 14
	style.corner_radius_bottom_left = 14
	style.corner_radius_bottom_right = 14
	style.content_margin_left = 18
	style.content_margin_right = 18
	style.content_margin_top = 16
	style.content_margin_bottom = 16
	return style

func _open_dungeon_creator() -> void:
	get_tree().change_scene_to_file("res://scenes/main.tscn")

func _open_mod_repository() -> void:
	OS.shell_open(REPOSITORY_URL)
