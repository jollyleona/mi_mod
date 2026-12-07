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

	print("TEST: project hub and project navigation cards")
	var menu_script := load("res://scripts/main_menu.gd") as Script
	if not _check(menu_script != null and menu_script.can_instantiate(), "La pantalla principal no compila."):
		return
	var menu_scene := load("res://scenes/main_menu.tscn") as PackedScene
	if not _check(menu_scene != null, "No se puede cargar la pantalla principal."):
		return
	var menu_instance := menu_scene.instantiate()
	root.add_child(menu_instance)
	await process_frame
	if not _check(menu_instance.get_child_count() >= 2, "La página principal no construye su interfaz."):
		return
	var initial_project_count := (menu_instance.get("projects") as Array).size()
	if not _check(initial_project_count >= 1, "La biblioteca no crea un proyecto inicial."):
		return
	if not _check(str(menu_instance.get("display_mode")) == "grid" and menu_instance.get("project_list") is GridContainer, "La biblioteca no inicia en cuadrícula con vistas previas."):
		return
	menu_instance.call("_set_display_mode", "list")
	if not _check(menu_instance.get("project_list") is VBoxContainer, "La vista de lista no cambia el contenedor."):
		return
	menu_instance.call("_set_display_mode", "grid")
	if not _check(menu_instance.get("project_list") is GridContainer, "La vista de cuadrícula no se puede recuperar."):
		return
	var test_project: Dictionary = menu_instance.call("_create_project_record", "Test Dungeon", ["ci", "stone"], "Pruebas", false)
	menu_instance.call("_toggle_favorite", str(test_project.get("id", "")))
	var saved_projects: Array = menu_instance.get("projects")
	var favorite_found := false
	for saved_project in saved_projects:
		if str(saved_project.get("id", "")) == str(test_project.get("id", "")):
			favorite_found = bool(saved_project.get("favorite", false)) and saved_project.get("tags", []).size() == 2
	if not _check(favorite_found, "La biblioteca no conserva favoritos y etiquetas por proyecto."):
		return
	menu_instance.queue_free()
	await process_frame
	print("TEST: compile main editor script")
	var main_script := load("res://scripts/main.gd") as Script
	if not _check(main_script != null and main_script.can_instantiate(), "El script principal no compila o no se puede instanciar."):
		return

	print("TEST: load editor scene")
	var packed := load("res://scenes/main.tscn") as PackedScene
	if not _check(packed != null, "No se pudo cargar la escena principal."):
		return
	var editor := packed.instantiate()
	root.add_child(editor)
	await process_frame
	await process_frame

	print("TEST: independent mirror axis offset controls")
	var mirror_axes: Dictionary = editor.get("mirror_axes")
	var mirror_controls: Dictionary = editor.get("mirror_axis_adjust_buttons")
	var mirror_center_before: Vector2 = editor.get("mirror_center")
	var mirror_y_before: float = float(editor.get("mirror_center_y"))
	for axis in ["X", "Y", "Z"]:
		var axis_controls: Dictionary = mirror_controls.get(axis, {})
		var minus_control := axis_controls.get("minus") as Button
		var plus_control := axis_controls.get("plus") as Button
		if not _check(minus_control != null and plus_control != null and not minus_control.visible and not plus_control.visible, "Los controles +/− deben estar ocultos mientras el eje %s está desactivado." % axis):
			return
	editor.call("_select_mirror_axis", "X")
	var x_controls: Dictionary = mirror_controls.get("X", {})
	var x_plus := x_controls.get("plus") as Button
	var x_minus := x_controls.get("minus") as Button
	if not _check(x_plus.visible and x_minus.visible, "Al activar X deben aparecer sus botones +/−."):
		return
	var x_adjust_stack := x_controls.get("stack") as VBoxContainer
	if not _check(x_adjust_stack != null and x_adjust_stack.get_child_count() == 2 and x_adjust_stack.get_child(0) == x_plus and x_adjust_stack.get_child(1) == x_minus, "Los botones + y − deben quedar apilados verticalmente, con + encima de −."):
		return
	var mirror_planes: Dictionary = editor.get("mirror_plane_nodes")
	var x_plane := mirror_planes.get("X") as MeshInstance3D
	var y_plane := mirror_planes.get("Y") as MeshInstance3D
	var z_plane := mirror_planes.get("Z") as MeshInstance3D
	var x_plane_before := x_plane.position
	var y_plane_before_x := y_plane.position
	var z_plane_before_x := z_plane.position
	var mirror_material := x_plane.material_override as StandardMaterial3D
	if not _check(mirror_material != null and is_equal_approx(mirror_material.albedo_color.a, 0.075), "Los planos de espejo deben usar la nueva opacidad más baja."):
		return
	editor.call("_adjust_mirror_axis", "X", 1.0)
	var mirror_center_after_x: Vector2 = editor.get("mirror_center")
	if not _check(is_equal_approx(mirror_center_after_x.x, mirror_center_before.x + 1.0) and is_equal_approx(mirror_center_after_x.y, mirror_center_before.y), "El control X debe desplazar únicamente la coordenada X."):
		return
	if not _check(is_equal_approx(x_plane.position.x, x_plane_before.x + 1.0) and y_plane.position.is_equal_approx(y_plane_before_x) and z_plane.position.is_equal_approx(z_plane_before_x), "Mover el espejo X no debe desplazar visualmente los planos Y/Z."):
		return
	editor.call("_select_mirror_axis", "Y")
	var y_controls: Dictionary = mirror_controls.get("Y", {})
	if not _check((y_controls.get("plus") as Button).visible, "Al activar Y deben aparecer sus botones +/−."):
		return
	var x_plane_before_y := x_plane.position
	var y_plane_before_y := y_plane.position
	var z_plane_before_y := z_plane.position
	editor.call("_adjust_mirror_axis", "Y", -1.0)
	if not _check(is_equal_approx(float(editor.get("mirror_center_y")), mirror_y_before - 1.0), "El control Y debe desplazar únicamente la coordenada Y."):
		return
	if not _check(x_plane.position.is_equal_approx(x_plane_before_y) and is_equal_approx(y_plane.position.y, y_plane_before_y.y - 1.0) and z_plane.position.is_equal_approx(z_plane_before_y), "Mover el espejo Y no debe desplazar visualmente los planos X/Z."):
		return
	editor.call("_select_mirror_axis", "Z")
	var z_controls: Dictionary = mirror_controls.get("Z", {})
	var x_plane_before_z := x_plane.position
	var y_plane_before_z := y_plane.position
	var z_plane_before_z := z_plane.position
	editor.call("_adjust_mirror_axis", "Z", 1.0)
	var mirror_center_after_z: Vector2 = editor.get("mirror_center")
	if not _check(is_equal_approx(mirror_center_after_z.y, mirror_center_before.y + 1.0), "El control Z debe desplazar únicamente la coordenada Z."):
		return
	if not _check(x_plane.position.is_equal_approx(x_plane_before_z) and y_plane.position.is_equal_approx(y_plane_before_z) and is_equal_approx(z_plane.position.z, z_plane_before_z.z + 1.0), "Mover el espejo Z no debe desplazar visualmente los planos X/Y."):
		return
	if not _check(bool(mirror_axes["X"]) and bool(mirror_axes["Y"]) and bool(mirror_axes["Z"]), "Los tres ejes deben poder permanecer activos simultáneamente."):
		return
	editor.call("_select_mirror_axis", "X")
	if not _check(not (x_plus.visible or x_minus.visible) and (y_controls.get("plus") as Button).visible and (z_controls.get("plus") as Button).visible, "Desactivar X debe ocultar solo sus controles y conservar Y/Z."):
		return
	editor.call("_select_mirror_axis", "Y")
	editor.call("_select_mirror_axis", "Z")

	print("TEST: portrait/landscape mobile layout and sensor rotation")
	editor.size = Vector2(900, 400)
	var mobile_layout: BoxContainer = editor.get("root_layout")
	var mobile_catalog: PanelContainer = editor.get("catalog_panel")
	var mobile_viewport: SubViewportContainer = editor.get("viewport_container")
	if not _check(int(ProjectSettings.get_setting("display/window/handheld/orientation", 0)) == 6, "Android no está configurado para permitir giro vertical y horizontal."):
		return
	editor.call("_set_responsive_layout", true, true)
	await process_frame
	if not _check(mobile_layout != null and not mobile_layout.vertical, "El modo horizontal no organiza el espacio de trabajo en filas."):
		return
	if not _check(mobile_catalog != null and mobile_catalog.custom_minimum_size.x >= 176.0 and mobile_catalog.custom_minimum_size.x <= 236.0, "La biblioteca horizontal no calcula un ancho seguro para el teléfono."):
		return
	if not _check(mobile_viewport != null and mobile_viewport.stretch, "El visor horizontal no se ajusta al tamaño real disponible y podría quedar recortado."):
		return
	editor.size = Vector2(400, 900)
	editor.call("_set_responsive_layout", true, false)
	await process_frame
	if not _check(mobile_layout.vertical, "El modo vertical no reorganiza la interfaz en columnas."):
		return
	if not _check(mobile_catalog.custom_minimum_size.y >= 180.0 and mobile_viewport.custom_minimum_size.y >= 160.0 and mobile_viewport.stretch, "El modo vertical no adapta el visor y la biblioteca al formato alto del teléfono."):
		return
	editor.size = Vector2(1280, 720)
	editor.call("_set_responsive_layout", false, false)
	await process_frame
	if not _check(not mobile_layout.vertical and is_equal_approx(mobile_catalog.custom_minimum_size.x, 300.0), "El diseño de escritorio ha cambiado inesperadamente."):
		return
	var desktop_toolbar: PanelContainer = editor.get("tool_panel_container")
	if not _check(desktop_toolbar != null and is_equal_approx(desktop_toolbar.custom_minimum_size.y, 120.0), "La barra inferior de escritorio no se ha compactado."):
		return
	if not _check(is_equal_approx(mobile_catalog.custom_minimum_size.x, 300.0), "La biblioteca lateral de escritorio no se ha estrechado."):
		return

	print("TEST: odd-sized build base keeps whole-block grid alignment")
	var old_width := float(editor.get("base_width"))
	var old_length := float(editor.get("base_length"))
	editor.set("base_width", 5.0)
	editor.set("base_length", 7.0)
	editor.call("_update_base_geometry")
	var odd_floor: MeshInstance3D = editor.get("floor_mesh_instance")
	var odd_body: StaticBody3D = editor.get("floor_body")
	var odd_min_x := floorf(8.0 - 2.5)
	var odd_min_z := floorf(8.0 - 3.5)
	if not _check(is_equal_approx(odd_floor.position.x - 2.5, odd_min_x) and is_equal_approx(odd_floor.position.z - 3.5, odd_min_z), "La base impar debe comenzar en coordenadas enteras."):
		return
	if not _check(odd_body.position.is_equal_approx(odd_floor.position + Vector3(0.0, -0.03, 0.0)), "La colisión debe coincidir con el suelo de la cuadrícula impar."):
		return
	var first_cell := bool(editor.call("_is_inside_build_base", Vector3i(int(odd_min_x), 0, int(odd_min_z))) )
	var outside_cell := bool(editor.call("_is_inside_build_base", Vector3i(int(odd_min_x + 5.0), 0, int(odd_min_z))))
	if not _check(first_cell and not outside_cell, "Los límites de la base impar deben coincidir con las celdas."):
		return
	var target: Vector3i = editor.call("_target_position_from_hit", Vector3(odd_min_x + 1.99, 0.0, odd_min_z + 2.99), Vector3.UP, false)
	if not _check(target == Vector3i(int(odd_min_x + 1.0), 0, int(odd_min_z + 2.0)), "El cursor debe elegir una única celda completa."):
		return
	var center_button := editor.get("mirror_center_button") as Button
	if not _check(center_button != null, "Falta el botón para centrar los espejos en la base."):
		return
	center_button.pressed.emit()
	var odd_mirror_center: Vector2 = editor.get("mirror_center")
	if not _check(is_equal_approx(odd_mirror_center.x, odd_min_x + 2.5) and is_equal_approx(odd_mirror_center.y, odd_min_z + 3.5), "El centro de una base impar debe quedar exactamente en medio bloque en X y Z."):
		return
	editor.call("_select_mirror_axis", "X")
	editor.call("_select_mirror_axis", "Z")
	var odd_mirror_positions: Array = editor.call("_mirror_positions", Vector3i(6, 0, 5))
	if not _check(odd_mirror_positions.has(Vector3i(9, 0, 5)) and odd_mirror_positions.has(Vector3i(6, 0, 10)) and odd_mirror_positions.has(Vector3i(9, 0, 10)), "El espejo centrado en medio bloque debe reflejar correctamente las posiciones de una base impar."):
		return
	editor.call("_select_mirror_axis", "X")
	editor.call("_select_mirror_axis", "Z")
	editor.set("base_width", old_width)
	editor.set("base_length", old_length)
	editor.call("_update_base_geometry")

	print("TEST: vanilla block registry and texture map")
	var catalog_value: Variant = editor.get("block_catalog")
	if not _check(catalog_value is Array, "La escena no inicializó el catálogo; el script principal puede no haber cargado."):
		return
	var catalog: Array = catalog_value
	if not _check(catalog.size() == 1061, "El catálogo no contiene 1.060 bloques vanilla más el bloque Mena Tier I de Mi Mod."):
		return
	var mod_ore_found := false
	for catalog_entry in catalog:
		if str(catalog_entry.get("id", "")) == "mi_mod:mine_ore_marker" and str(catalog_entry.get("category", "")) == "Mi Mod":
			mod_ore_found = true
	if not _check(mod_ore_found, "Mena Tier I no aparece en su categoría independiente Mi Mod."):
		return
	var texture_map: Dictionary = editor.get("block_texture_map")
	if not _check(texture_map.size() >= 500, "El mapa no contiene las texturas disponibles del catálogo."):
		return
	if not _check(texture_map.has("minecraft:stone"), "Falta la textura de piedra."):
		return

	print("TEST: embedded original Minecraft block textures")
	var stone_texture: Texture2D = editor.call("_load_block_texture", "minecraft:stone")
	if not _check(stone_texture != null, "No se ha integrado la textura original de piedra."):
		return

	print("TEST: block labels hide Minecraft IDs while retaining internal IDs")
	var search_control := editor.get("search_field") as LineEdit
	var visible_block_list := editor.get("block_list") as ItemList
	search_control.text = "minecraft:stone"
	editor.call("_refresh_catalog")
	if not _check(visible_block_list.get_item_count() > 0 and visible_block_list.get_item_text(0) == "📍 Stone", "El catálogo muestra la ID junto al nombre del bloque."):
		return
	if not _check(str(visible_block_list.get_item_metadata(0)) == "minecraft:stone", "El catálogo no conserva la ID como dato interno del bloque."):
		return
	search_control.text = ""
	editor.call("_refresh_catalog")

	print("TEST: block placement and slab half-height")
	if not _check(bool(editor.call("_place_block", Vector3i(1,0,2), "minecraft:stone")), "No se pudo colocar piedra."):
		return
	if not _check(bool(editor.call("_place_block", Vector3i(2,0,2), "minecraft:oak_slab", {"type":"bottom"})), "No se pudo colocar losa inferior."):
		return
	if not _check(bool(editor.call("_place_block", Vector3i(3,1,2), "minecraft:oak_slab", {"type":"top"})), "No se pudo colocar losa superior."):
		return
	var placed: Dictionary = editor.get("placed_blocks")
	if not _check(placed.size() == 3, "Los bloques o las losas no se han guardado."):
		return

	print("TEST: building is restricted to the base boundaries")
	editor.call("_on_base_width_changed", 32)
	editor.call("_on_base_length_changed", 32)
	var placed_before_bounds: int = (editor.get("placed_blocks") as Dictionary).size()
	if not _check(not bool(editor.call("_place_block", Vector3i(24,0,2), "minecraft:stone")), "Se pudo colocar un bloque fuera del borde +X de la base."):
		return
	if not _check(not bool(editor.call("_place_block", Vector3i(-9,0,2), "minecraft:stone")), "Se pudo colocar un bloque fuera del borde -X de la base."):
		return
	if not _check(not bool(editor.call("_place_block", Vector3i(2,0,24), "minecraft:stone")), "Se pudo colocar un bloque fuera del borde +Z de la base."):
		return
	if not _check(not bool(editor.call("_place_block", Vector3i(2,0,-9), "minecraft:stone")), "Se pudo colocar un bloque fuera del borde -Z de la base."):
		return
	if not _check(not bool(editor.call("_place_block_fast_empty", Vector3i(24,0,2), "minecraft:stone", {})), "La ruta rápida permitió construir fuera de la base."):
		return
	if not _check(not bool(editor.call("_add_block_visual", Vector3i(24,0,2), "minecraft:stone", {})), "La carga/creación directa permitió construir fuera de la base."):
		return
	if not _check(bool(editor.call("_place_block", Vector3i(-8,0,-8), "minecraft:stone")), "No se puede construir justo en la esquina interior de la base."):
		return
	if not _check(bool(editor.call("_place_block", Vector3i(23,0,23), "minecraft:stone")), "No se puede construir junto al borde interior de la base."):
		return
	if not _check((editor.get("placed_blocks") as Dictionary).size() == placed_before_bounds + 2, "Se han añadido bloques incorrectos durante la prueba de límites."):
		return
	editor.call("_remove_block", Vector3i(-8,0,-8))
	editor.call("_remove_block", Vector3i(23,0,23))
	editor.call("_on_base_width_changed", 48)
	editor.call("_on_base_length_changed", 48)


	print("TEST: individual block pins, arrows and responsive layouts")
	var resize_button := editor.get("interface_resize_button") as Button
	var anchor_button := editor.get("catalog_anchor_button") as Button
	var previous_button := editor.get("catalog_previous_button") as Button
	var next_button := editor.get("catalog_next_button") as Button
	var catalog_panel: PanelContainer = editor.get("catalog_panel")
	var catalog_column: VBoxContainer = editor.get("catalog_column")
	var block_list: ItemList = editor.get("block_list")
	var controls: BoxContainer = editor.get("catalog_controls")
	if not _check(resize_button != null and anchor_button != null and previous_button != null and next_button != null and catalog_column != null and block_list != null and controls != null and anchor_button.get_parent() is HBoxContainer, "Faltan controles de la biblioteca de bloques."):
		return
	if not _check(catalog_column.get_child(1) == controls and catalog_column.get_child(2) == block_list, "La biblioteca no mantiene la lista debajo de los controles o conserva el botón global de fijación."):
		return
	var pinned_ids: Dictionary = editor.get("pinned_block_ids")
	if not _check(pinned_ids.is_empty(), "La lista empieza con bloques fijados inesperadamente."):
		return
	var search_control := editor.get("search_field") as LineEdit
	search_control.text = "minecraft:stone"
	editor.call("_refresh_catalog")
	if not _check(block_list.item_count == 1 and block_list.get_item_text(0) == "📍 Stone", "La chincheta individual no aparece junto al nombre del bloque."):
		return
	editor.call("_on_catalog_item_clicked", 0, Vector2(50, 5), MOUSE_BUTTON_LEFT, 0)
	pinned_ids = editor.get("pinned_block_ids")
	if not _check(bool(pinned_ids.get("minecraft:stone", false)) and block_list.get_item_text(0) == "📌 Stone", "Pulsar la chincheta no fija el bloque seleccionado."):
		return
	search_control.text = ""
	editor.call("_refresh_catalog")
	if not _check(block_list.item_count > 0 and str(block_list.get_item_metadata(0)) == "minecraft:stone", "El bloque fijado no aparece al principio de la lista."):
		return
	editor.call("_on_catalog_item_clicked", 0, Vector2(50, 5), MOUSE_BUTTON_LEFT, 0)
	pinned_ids = editor.get("pinned_block_ids")
	if not _check(not pinned_ids.has("minecraft:stone"), "Pulsar de nuevo la chincheta no desfija el bloque."):
		return
	var stone_original_index := -1
	for item_index in range(block_list.item_count):
		if str(block_list.get_item_metadata(item_index)) == "minecraft:stone":
			stone_original_index = item_index
			break
	search_control.text = "minecraft:stone"
	editor.call("_refresh_catalog")
	search_control.text = ""
	editor.call("_refresh_catalog")
	var stone_restored_index := -1
	for item_index in range(block_list.item_count):
		if str(block_list.get_item_metadata(item_index)) == "minecraft:stone":
			stone_restored_index = item_index
			break
	if not _check(stone_original_index >= 0 and stone_restored_index == stone_original_index, "El bloque desfijado no recupera su posición original."):
		return
	editor.call("_toggle_interface_resize")
	if not _check(not bool(editor.get("interface_resize_enabled")), "El botón superior no desactiva el redimensionado de paneles."):
		return
	editor.call("_toggle_interface_resize")
	if not _check(bool(editor.get("interface_resize_enabled")), "El botón superior no vuelve a activar el redimensionado de paneles."):
		return
	var original_catalog_parent := catalog_panel.get_parent()
	editor.call("_toggle_catalog_anchor")
	if not _check(bool(editor.get("catalog_is_floating")) and catalog_panel.get_parent() == editor, "La biblioteca no se puede desanclar como panel flotante."):
		return
	editor.call("_toggle_catalog_anchor")
	if not _check(not bool(editor.get("catalog_is_floating")) and catalog_panel.get_parent() == original_catalog_parent and str(anchor_button.text) == "Desanclar", "La biblioteca no vuelve a anclarse a su posición original."):
		return
	var before_arrow_id := str(editor.get("selected_block_id"))
	next_button.pressed.emit()
	if not _check(str(editor.get("selected_block_id")) != before_arrow_id, "La flecha derecha no cambia al siguiente bloque."):
		return
	previous_button.pressed.emit()
	if not _check(str(editor.get("selected_block_id")) == before_arrow_id, "La flecha izquierda no vuelve al bloque anterior."):
		return
	var original_size: Vector2 = editor.size
	editor.size = Vector2(700, 500)
	editor.call("_set_responsive_layout", false, false)
	await process_frame
	var root_layout: BoxContainer = editor.get("root_layout")
	if not _check(root_layout.vertical and catalog_panel.size_flags_horizontal == Control.SIZE_EXPAND_FILL, "La interfaz no cambia a distribución compacta al reducir la ventana."):
		return
	editor.size = Vector2(1280, 720)
	editor.call("_set_responsive_layout", false, false)
	await process_frame
	if not _check(not root_layout.vertical and catalog_panel.size_flags_horizontal == Control.SIZE_SHRINK_END and catalog_panel.custom_minimum_size.x >= 224.0, "La interfaz no recupera la distribución amplia al aumentar la ventana."):
		return
	editor.size = original_size
	editor.call("_set_responsive_layout", OS.has_feature("mobile"), OS.has_feature("mobile") and editor.size.x > editor.size.y)
	var before_cycle_id := str(editor.get("selected_block_id"))
	editor.call("_cycle_catalog_block", 1)
	if not _check(str(editor.get("selected_block_id")) != before_cycle_id, "La flecha abajo no cambia el bloque activo del catálogo."):
		return
	editor.call("_cycle_catalog_block", -1)
	if not _check(str(editor.get("selected_block_id")) == before_cycle_id, "La flecha arriba no vuelve al bloque anterior del catálogo."):
		return

	print("TEST: rectangle selection and three-axis gizmo")
	var selection_probe: Dictionary = {Vector3i(1,0,2): true, Vector3i(2,0,2): true}
	editor.set("selected_blocks", selection_probe)
	editor.call("_refresh_selection_visuals")
	var gizmo: Node3D = editor.get("selection_gizmo")
	if not _check(gizmo != null and gizmo.get_child_count() == 3, "La selección no muestra los tres ejes X/Y/Z."):
		return
	if not _check(editor.get("transform_mode") == "extend", "El modo inicial de los ejes no es extender."):
		return
	editor.set("transform_mode", "move")
	if not _check(editor.get("transform_mode") == "move", "No se puede alternar al modo mover."):
		return
	editor.set("transform_mode", "extend")

	print("TEST: template manager closes from the window title-bar X")
	editor.call("_open_template_manager")
	await process_frame
	var template_manager: Window = null
	for child in editor.get_children():
		if child is Window and (child as Window).title == "Plantillas de habitaciones":
			template_manager = child as Window
			break
	if not _check(template_manager != null, "No se pudo abrir la ventana de plantillas."):
		return
	template_manager.close_requested.emit()
	await process_frame
	if not _check(not is_instance_valid(template_manager), "La X de la ventana de plantillas no la cierra."):
		return

	print("TEST: template preview opens without applying the template")
	editor.call("_open_template_preview", "Test preview", {"size":[2,2,2], "blocks":[{"pos":[0,0,0],"id":"minecraft:stone","properties":{},"layer":"Suelo"}]})
	await process_frame
	var preview_window_found := false
	for child in editor.get_children():
		if child is Window and (child as Window).title == "Vista previa · Test preview":
			var preview_viewport := (child as Window).find_child("TemplatePreviewViewport", true, false) as SubViewport
			var preview_scene: Node3D = null
			if preview_viewport != null and preview_viewport.get_child_count() > 0:
				preview_scene = preview_viewport.get_child(0) as Node3D
			var has_preview_mesh := false
			if preview_scene != null:
				for preview_child in preview_scene.get_children():
					if preview_child is MeshInstance3D and (preview_child as MeshInstance3D).mesh is BoxMesh:
						has_preview_mesh = true
			preview_window_found = preview_viewport != null and preview_scene != null and has_preview_mesh
			(child as Window).queue_free()
	if not _check(preview_window_found, "La ventana emergente no contiene una estructura 3D renderizable."):
		return

	print("TEST: mirror axis switches toggle independently and combine")
	var mirror_axis_buttons: Dictionary = editor.get("mirror_axis_buttons")
	if not _check(mirror_axis_buttons.size() == 3, "El espejo no tiene exactamente tres interruptores de eje."):
		return
	for axis in ["X", "Y", "Z"]:
		var axis_button := mirror_axis_buttons.get(axis) as Button
		if not _check(axis_button != null and axis_button.text == axis and axis_button.toggle_mode, "El control %s no es un interruptor independiente." % axis):
			return
		editor.call("_select_mirror_axis", axis)
		if not _check(bool(editor.get("mirror_axes").get(axis, false)) and axis_button.button_pressed, "Pulsar %s no lo activa." % axis):
			return
	if not _check(int(editor.get("mirror_mode_value")) == 1 and editor.call("_active_mirror_axes").size() == 3, "No se pueden mantener los tres ejes activos a la vez."):
		return
	var triple_mirrored: Array = editor.call("_mirror_positions", Vector3i(3,4,5))
	if not _check(triple_mirrored.size() == 8, "Activar X, Y y Z no genera las ocho combinaciones de simetría."):
		return
	editor.call("_select_mirror_axis", "Y")
	if not _check(not bool(editor.get("mirror_axes").get("Y", true)) and not (mirror_axis_buttons["Y"] as Button).button_pressed and editor.call("_active_mirror_axes").size() == 2, "Pulsar Y por segunda vez no lo desactiva de forma independiente."):
		return
	editor.call("_select_mirror_axis", "X")
	editor.call("_select_mirror_axis", "Z")
	if not _check(int(editor.get("mirror_mode_value")) == 0 and editor.call("_active_mirror_axes").is_empty(), "El espejo no se desactiva al apagar el último eje."):
		return
	editor.call("_select_mirror_axis", "X")
	editor.set("mirror_center", Vector2(2.0, 8.0))
	var sample_template := {"size":[4,2,3], "origin":[0,0,0], "blocks":[{"pos":[0,0,1],"id":"minecraft:stone","properties":{},"layer":"Suelo"}]}
	var mirrored_template: Dictionary = editor.call("_mirror_template_data", sample_template)
	var mirrored_positions: Dictionary = {}
	for mirrored_record in mirrored_template.get("blocks", []):
		var mirrored_pos: Array = mirrored_record.get("pos", [])
		mirrored_positions[int(mirrored_pos[0])] = true
	if not _check(mirrored_positions.has(0) and mirrored_positions.has(4) and mirrored_template.get("blocks", []).size() == 2, "El espejo X no utiliza la coordenada X configurada al aplicar la plantilla."):
		return
	var base_spin := editor.get("base_width_spin") as SpinBox
	if not _check(base_spin.get_line_edit() != null and not base_spin.get_line_edit().select_all_on_focus, "Pulsar las flechas de un control numérico selecciona el texto del número."):
		return
	editor.set("mirror_center", Vector2(8.0, 8.0))
	editor.set("mirror_center_y", 0.0)
	
	if not _check(editor.get("slab_half_group") is ButtonGroup and editor.get("stair_facing_group") is ButtonGroup and editor.get("stair_half_group") is ButtonGroup, "Las opciones de losas y escaleras no usan botones directos."):
		return
	editor.set("selected_block_id", "minecraft:stone")
	editor.call("_refresh_block_property_controls")
	if not _check(not (editor.get("slab_options_container") as HBoxContainer).visible and not (editor.get("stair_options_container") as HBoxContainer).visible, "Las opciones especiales aparecen con un bloque normal."):
		return
	editor.set("selected_block_id", "minecraft:oak_slab")
	editor.call("_refresh_block_property_controls")
	if not _check((editor.get("slab_options_container") as HBoxContainer).visible and not (editor.get("stair_options_container") as HBoxContainer).visible, "Las opciones de losa no aparecen solo al seleccionar una losa."):
		return
	editor.set("selected_block_id", "minecraft:oak_stairs")
	editor.call("_refresh_block_property_controls")
	if not _check(not (editor.get("slab_options_container") as HBoxContainer).visible and (editor.get("stair_options_container") as HBoxContainer).visible, "Las opciones de escalera no aparecen solo al seleccionar escaleras."):
		return
	editor.call("_on_stair_facing_changed", "east")
	editor.call("_on_stair_half_changed", "top")
	var stair_properties: Dictionary = editor.call("_default_properties_for_selected")
	if not _check(stair_properties.get("facing") == "east" and stair_properties.get("half") == "top", "La orientación o mitad de la escalera no se guarda en sus propiedades."):
		return
	editor.set("selected_block_id", "minecraft:stone")
	editor.call("_refresh_block_property_controls")
	editor.call("_select_mirror_axis", "Y")
	var y_mirrored: Array = editor.call("_mirror_positions", Vector3i(3,4,5))
	if not _check(y_mirrored.has(Vector3i(3,-4,5)), "El espejo en el eje Y no refleja alrededor del centro configurado."):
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
	var saved_base: Array = room_data.get("base", [])
	var saved_layers: Array = room_data.get("layers", [])
	if not _check(saved_base.size() >= 2 and int(saved_base[0]) == 48 and int(saved_base[1]) == 48, "El .mroom no conserva el tamaño de base: " + str(saved_base)):
		return
	if not _check(saved_layers.size() >= 4, "El .mroom no conserva el catálogo de capas: " + str(saved_layers)):
		return
	if not _check(room_data.get("blocks", [])[0].has("layer"), "Los bloques guardados no indican su capa."):
		return

	editor.call("_load_room_from_path", room_path)
	placed = editor.get("placed_blocks")
	if not _check(placed.size() == 3, "La carga del .mroom no restaura los tres bloques."):
		return
	if not _check(placed.has(Vector3i(3,1,2)), "La losa superior no conserva su altura de medio bloque."):
		return

	print("TEST: NBT structure serialization and standard GZIP")
	var nbt: PackedByteArray = editor.call("_build_nbt_bytes")
	if not _check(nbt.size() > 40, "El NBT generado es demasiado pequeño."):
		return
	if not _check(nbt[0] == 10 and nbt[1] == 0 and nbt[2] == 0, "El NBT no inicia con TAG_Compound sin nombre."):
		return
	var nbt_path := "/tmp/mi-mod-dungeon-creator-test.nbt"
	editor.call("_export_nbt_to_path", nbt_path)
	if not _check(FileAccess.file_exists(nbt_path), "No se creó el fichero NBT."):
		return
	var gzip_file := FileAccess.open(nbt_path, FileAccess.READ)
	if not _check(gzip_file != null, "No se pudo leer el fichero NBT."):
		return
	var gzip_bytes := gzip_file.get_buffer(gzip_file.get_length())
	gzip_file.close()
	if not _check(gzip_bytes.size() > 18 and gzip_bytes[0] == 31 and gzip_bytes[1] == 139, "El fichero no tiene cabecera GZIP estándar."):
		return
	var restored := gzip_bytes.decompress_dynamic(1048576, FileAccess.COMPRESSION_GZIP)
	if not _check(restored == nbt, "El GZIP no se descomprime al NBT original."):
		return
	print("PASS: NBT GZIP generado y descomprimible.")
	var nbt_reader_script := load("res://scripts/nbt_reader.gd") as Script
	if not _check(nbt_reader_script != null and nbt_reader_script.can_instantiate(), "El lector NBT no se puede cargar."):
		return
	var nbt_reader: Variant = nbt_reader_script.new()
	var imported_data: Dictionary = nbt_reader.parse_file(nbt_path)
	if not _check(imported_data.has("root") and imported_data["root"].get("palette", []).size() > 0 and imported_data["root"].get("blocks", []).size() > 0, "El lector no interpreta la palette y los bloques del NBT exportado."):
		return
	print("PASS: NBT import parser reads compressed structure palette and blocks.")
	var exported_block_count: int = imported_data["root"].get("blocks", []).size()
	editor.call("_import_nbt_from_path", nbt_path)
	if not _check((editor.get("placed_blocks") as Dictionary).size() == exported_block_count, "La importación NBT no reconstruye todos los bloques exportados."):
		return
	editor.call("_load_room_from_path", room_path)
	if not _check((editor.get("placed_blocks") as Dictionary).size() == 3, "La restauración de la sala tras la prueba NBT ha fallado."):
		return

	print("TEST: built-in and editable room templates")
	var template_script := load("res://scripts/template_store.gd") as Script
	if not _check(template_script != null and template_script.can_instantiate(), "El gestor de plantillas no se puede cargar."):
		return
	var template_store: Variant = template_script.new()
	var built_in_templates: Array = template_store.load_all()
	if not _check(built_in_templates.size() >= 5, "No se han creado las plantillas iniciales."):
		return
	var test_template_id: String = template_store.create_template("CI template", JSON.parse_string(editor.call("_serialize_room")))
	if not _check(not test_template_id.is_empty() and template_store.update_template(test_template_id, "CI template updated", JSON.parse_string(editor.call("_serialize_room"))), "No se pudo crear o modificar una plantilla."):
		return
	if not _check(template_store.delete_template(test_template_id), "No se pudo eliminar una plantilla propia."):
		return

	print("TEST: door tool marks existing blocks without creating a frame")
	var before_door_count: int = (editor.get("placed_blocks") as Dictionary).size()
	var door_start := {"pos": Vector3i(1,0,2), "normal": Vector3(0,0,-1)}
	var door_end := {"grid_pos": Vector3i(3,0,2)}
	var candidates: Array = editor.call("_door_blocks_in_drag", door_start, door_end)
	if not _check(candidates.size() == 3, "La selección de puerta no detecta los tres bloques existentes del tramo."):
		return
	editor.call("_begin_history_action")
	editor.call("_mark_dragged_door", door_start, door_end)
	editor.call("_commit_history_action")
	placed = editor.get("placed_blocks")
	if not _check(placed.size() == before_door_count, "Marcar una puerta ha creado o eliminado bloques."):
		return
	var marked_doors: Array = editor.get("room_doors")
	if not _check(marked_doors.size() == 2 and marked_doors[1].get("blocks", []).size() == 3, "La puerta no conserva la lista de bloques existentes marcados."):
		return
	var door_selection: Dictionary = editor.get("selected_blocks")
	if not _check(door_selection.size() == 3, "Los bloques marcados como puerta no quedan seleccionados visualmente."):
		return
	editor.call("_rebuild_door_markers")
	var door_nodes: Array = editor.get("door_nodes")
	if not _check(door_nodes.size() >= 2, "No se reconstruyeron los indicadores de puerta."):
		return
	var marked_overlay := (door_nodes.back() as Node3D).get_child(0) as MeshInstance3D
	if not _check(marked_overlay != null and marked_overlay.mesh is BoxMesh and marked_overlay.material_override is StandardMaterial3D and (marked_overlay.material_override as StandardMaterial3D).transparency == BaseMaterial3D.TRANSPARENCY_ALPHA, "La puerta no utiliza una superposición translúcida que cubra su área."):
		return
	var block_nodes: Dictionary = editor.get("block_nodes")
	var first_selected: StaticBody3D = block_nodes[Vector3i(1,0,2)]
	editor.call("_refresh_selection_visuals")
	var aggregate_outline := editor.get("selection_outline_instance") as MeshInstance3D
	if not _check(aggregate_outline != null and aggregate_outline.mesh is ImmediateMesh and aggregate_outline.visible, "La selección múltiple no genera el contorno agregado de bajo coste."):
		return
	if not _check(first_selected.get_node_or_null("SelectionOutline") == null, "La selección sigue creando nodos de contorno individuales por bloque."):
		return
	var catalog_list: ItemList = editor.get("block_list")
	var preview: TextureRect = editor.get("selected_block_preview")
	if not _check(catalog_list != null and catalog_list.custom_minimum_size.y >= 260 and catalog_list.item_count > 0, "El selector de bloques no está visible o no tiene espacio suficiente."):
		return
	var mod_category_visible := false
	for item_index in range(catalog_list.item_count):
		if str(catalog_list.get_item_metadata(item_index)) == "mi_mod:mine_ore_marker":
			mod_category_visible = catalog_list.get_item_text(item_index).contains("Mi Mod · ")
	if not _check(mod_category_visible, "Mena Tier I no se muestra visualmente bajo la categoría Mi Mod en la biblioteca."):
		return
	if not _check(preview != null and preview.texture != null, "La previsualización del bloque activo no aparece en el selector."):
		return

	print("TEST: undo and redo restore door marking metadata")
	editor.call("_undo")
	marked_doors = editor.get("room_doors")
	if not _check(marked_doors.size() == 1, "Ctrl+Z no deshizo la marca de puerta."):
		return
	editor.call("_redo")
	marked_doors = editor.get("room_doors")
	if not _check(marked_doors.size() == 2, "Ctrl+Y no rehízo la marca de puerta."):
		return
	var door_room_path := "user://door-marked.mroom"
	editor.call("_save_room_to_path", door_room_path)
	var door_json: Variant = JSON.parse_string(FileAccess.get_file_as_string(door_room_path))
	if not _check(door_json is Dictionary and door_json.get("doors", []).size() == 2 and door_json["doors"][1].get("blocks", []).size() == 3, "El .mroom no guarda los bloques marcados de la puerta."):
		return

	print("TEST: replace all selected blocks")
	var replace_selection: Dictionary = {Vector3i(1,0,2):true, Vector3i(2,0,2):true}
	editor.set("selected_blocks", replace_selection)
	editor.call("_replace_selection", "minecraft:dirt")
	placed = editor.get("placed_blocks")
	if not _check(str(placed[Vector3i(1,0,2)].get("id","")) == "minecraft:dirt" and str(placed[Vector3i(2,0,2)].get("id","")) == "minecraft:dirt", "Sustituir no cambió todos los bloques seleccionados."):
		return
	print("TEST: extend blocks continuously in both directions")
	editor.call("_restore_room_state", {"blocks":{Vector3i(1,0,2):{"id":"minecraft:stone","properties":{}}},"doors":[]})
	editor.set("selected_blocks", {Vector3i(1,0,2):true})
	editor.call("_extend_selection_preview", 0, 3)
	placed = editor.get("placed_blocks")
	if not _check(placed.has(Vector3i(2,0,2)) and placed.has(Vector3i(3,0,2)) and placed.has(Vector3i(4,0,2)), "Extender no prolongó el bloque de forma continua hacia +X."):
		return
	editor.call("_restore_room_state", {"blocks":{Vector3i(1,0,2):{"id":"minecraft:stone","properties":{}}},"doors":[]})
	editor.set("selected_blocks", {Vector3i(1,0,2):true})
	editor.call("_extend_selection_preview", 0, -2)
	placed = editor.get("placed_blocks")
	if not _check(placed.has(Vector3i(0,0,2)) and placed.has(Vector3i(-1,0,2)), "Extender no prolongó el bloque hacia -X."):
		return
	editor.call("_restore_room_state", {"blocks":{Vector3i(1,0,2):{"id":"minecraft:stone","properties":{}},Vector3i(10,0,2):{"id":"minecraft:dirt","properties":{}}},"doors":[]})
	editor.set("selected_blocks", {Vector3i(1,0,2):true})
	editor.set("gizmo_dragging", true)
	editor.call("_extend_selection_preview", 0, 2)
	placed = editor.get("placed_blocks")
	if not _check(placed.has(Vector3i(2,0,2)) and placed.has(Vector3i(3,0,2)) and placed.has(Vector3i(10,0,2)), "El estiramiento por filas no conserva los bloques existentes de la habitación."):
		return
	editor.call("_clear_gizmo_preview")
	placed = editor.get("placed_blocks")
	if not _check(placed.has(Vector3i(1,0,2)) and placed.has(Vector3i(10,0,2)) and not placed.has(Vector3i(2,0,2)), "Limpiar la previsualización eliminó bloques originales o dejó filas temporales."):
		return
	editor.set("gizmo_dragging", false)
	print("TEST: searchable brush materials in live result list")
	editor.call("_open_brush_editor")
	editor.call("_on_brush_material_search_changed", "diamond")
	await create_timer(0.25).timeout
	var brush_results: ItemList = editor.get("brush_material_results")
	if not _check(brush_results != null and brush_results.item_count > 0, "La búsqueda de materiales del pincel no devuelve resultados para diamond."):
		return
	var brush_results_scroll := editor.get("brush_results_scroll") as ScrollContainer
	if not _check(brush_results_scroll != null and brush_results_scroll.visible, "Los resultados del buscador no aparecen como desplegable al buscar."):
		return
	var brush_rows := editor.get("brush_rows") as VBoxContainer
	if not _check(editor.find_child("BrushActions", true, false) != null and editor.find_child("BrushMaterialsTitle", true, false) != null and brush_rows != null and brush_rows.get_child_count() > 0, "No se ve el listado de materiales que componen el pincel."):
		return
	var brush_actions := editor.find_child("BrushActions", true, false) as GridContainer
	var close_exists := false
	for action in brush_actions.get_children():
		if action is Button and (action as Button).text == "Cerrar":
			close_exists = true
	if not _check(not close_exists, "El editor de pinceles todavía muestra un botón Cerrar."):
		return

	var first_brush_material := str(brush_results.get_item_metadata(0))
	if not _check(first_brush_material.contains("diamond"), "El buscador del pincel no filtra por identificador de material."):
		return
	editor.call("_on_brush_material_search_changed", "Mena Tier I")
	await create_timer(0.25).timeout
	if not _check(brush_results.item_count == 1 and str(brush_results.get_item_metadata(0)) == "mi_mod:mine_ore_marker", "El buscador no encuentra Mena Tier I en la categoría Mi Mod."):
		return
	editor.call("_on_brush_material_search_changed", "")
	await create_timer(0.25).timeout
	if not _check(not brush_results_scroll.visible and not (editor.get("brush_add_found_button") as Button).visible, "El desplegable de materiales no se oculta al dejar de buscar."):
		return
	print("TEST: deleting saved brush presets")
	editor.set("brush_presets", {"TestBrush":[{"id":"minecraft:stone","weight":100.0}]})
	editor.call("_refresh_brush_preset_list", "TestBrush")
	editor.call("_delete_selected_brush_preset")
	if not _check(not (editor.get("brush_presets") as Dictionary).has("TestBrush"), "No se pudo eliminar un pincel guardado."):
		return
	print("TEST: linked square and free rectangular base")
	editor.set("base_linked", true)
	editor.call("_on_base_width_changed", 30)
	if not _check(is_equal_approx(float(editor.get("base_width")), 30.0) and is_equal_approx(float(editor.get("base_length")), 30.0), "La base vinculada no mantiene dimensiones cuadradas."):
		return
	editor.set("base_linked", false)
	print("TEST: fixed 1-block grid and symmetric base resizing")
	if not _check(is_equal_approx(float(editor.get("grid_spacing")), 1.0), "El tamaño de los cuadrados de la cuadrícula debe ser siempre de un bloque."):
		return
	editor.call("_on_base_width_changed", 32)
	editor.call("_on_base_length_changed", 24)
	var floor_mesh_node: MeshInstance3D = editor.get("floor_mesh_instance")
	var floor_plane := floor_mesh_node.mesh as PlaneMesh
	var floor_body_node: StaticBody3D = editor.get("floor_body")
	var floor_box := (editor.get("floor_shape") as CollisionShape3D).shape as BoxShape3D
	if not _check(is_equal_approx(float(editor.get("base_width")), 32.0) and is_equal_approx(float(editor.get("base_length")), 24.0) and floor_plane.size == Vector2(32.0, 24.0) and floor_box.size == Vector3(32.0, 0.2, 24.0), "La base visual o su colisión no se redimensionan."):
		return
	if not _check(floor_mesh_node.position.x == 8.0 and floor_mesh_node.position.z == 8.0 and floor_body_node.position.x == 8.0 and floor_body_node.position.z == 8.0, "El centro de la base se desplaza al cambiar su tamaño."):
		return
	var grid_instance: MeshInstance3D = editor.get("grid_mesh_instance")
	if not _check(grid_instance.mesh is ImmediateMesh, "No se reconstruye la cuadrícula al cambiar el tamaño de la base."):
		return
	editor.call("_on_base_width_changed", 48)
	editor.call("_on_base_length_changed", 48)
	if not _check(is_equal_approx(float(editor.get("base_width")), 48.0) and is_equal_approx(float(editor.get("base_length")), 48.0), "No se puede restaurar el tamaño inicial de la base."):
		return
	if not _check(str(editor.call("_choose_brush_block_id")) == str(editor.get("selected_block_id")), "El pincel normal no respeta el bloque activo."):
		return
	print("TEST: brush uses different materials on mirrored copies")
	var brush_probe_a := Vector3i(2, 0, 21)
	var brush_probe_b := Vector3i(14, 0, 21)
	for probe in [brush_probe_a, brush_probe_b]:
		var occupied_probe: Variant = editor.call("_find_block_in_cell", probe.x, 0, probe.z)
		if occupied_probe != null:
			editor.call("_remove_block", occupied_probe)
	editor.set("selected_block_id", "minecraft:stone")
	var brush_test_materials: Array[Dictionary] = [
		{"id":"minecraft:stone", "weight":100.0},
		{"id":"minecraft:granite", "weight":100.0}
	]
	editor.set("active_brush", brush_test_materials)
	editor.set("brush_random", true)
	print("BRUSH STATE: active=%s random=%s choices=%s/%s mirrors=%s" % [str(editor.get("active_brush")), str(editor.get("brush_random")), str(editor.call("_choose_brush_block_id")), str(editor.call("_choose_brush_block_id", "minecraft:stone")), str(editor.call("_mirror_positions", brush_probe_a))])
	editor.set("mirror_center", Vector2(8.0, 8.0))
	editor.set("mirror_axes", {"X":true, "Y":false, "Z":false})
	editor.call("_place_block_with_mirror", brush_probe_a)
	print("TEST: mirror deletion removes source and reflected copies")
	var mirror_delete_source := Vector3i(2, 0, 6)
	var mirror_delete_target := Vector3i(14, 0, 6)
	editor.call("_remove_block", mirror_delete_source)
	editor.call("_remove_block", mirror_delete_target)
	editor.call("_place_block", mirror_delete_source, "minecraft:stone", {})
	editor.call("_place_block", mirror_delete_target, "minecraft:stone", {})
	var removed_mirrored_count: int = editor.call("_remove_block_with_mirror", mirror_delete_source)
	placed = editor.get("placed_blocks")
	if not _check(removed_mirrored_count == 2 and not placed.has(mirror_delete_source) and not placed.has(mirror_delete_target), "El borrado con espejo X no elimina el bloque original y su copia reflejada."):
		return
	placed = editor.get("placed_blocks")
	if not _check(placed.has(brush_probe_a) and placed.has(brush_probe_b), "El pincel no ha colocado las dos posiciones reflejadas."):
		return
	print("MIRROR BRUSH IDS: %s / %s" % [str(placed[brush_probe_a].get("id")), str(placed[brush_probe_b].get("id"))])
	if not _check(str(placed[brush_probe_a].get("id")) != str(placed[brush_probe_b].get("id")), "El pincel debe poder asignar materiales distintos a los dos lados del espejo."):
		return
	editor.set("active_brush", [])
	editor.set("brush_random", false)
	editor.set("mirror_axes", {"X":false, "Y":false, "Z":false})
	editor.call("_remove_block", brush_probe_a)
	editor.call("_remove_block", brush_probe_b)
	print("TEST: half-block mirror center processes each symmetric pair only once")
	var saved_mirror_center: Vector2 = editor.get("mirror_center")
	var saved_mirror_axes: Dictionary = (editor.get("mirror_axes") as Dictionary).duplicate(true)
	var half_center_source := Vector3i(0, 0, 30)
	var half_center_reflection := Vector3i(1, 0, 30)
	var guard_left := Vector3i(-1, 0, 30)
	var guard_right := Vector3i(2, 0, 30)
	for cleanup_pos in [half_center_source, half_center_reflection, guard_left, guard_right]:
		editor.call("_remove_block", cleanup_pos)
	editor.set("mirror_center", Vector2(0.5, 8.0))
	editor.set("mirror_axes", {"X":true, "Y":false, "Z":false})
	editor.set("active_brush", [])
	editor.set("brush_random", false)
	editor.set("selected_block_id", "minecraft:stone")
	editor.call("_place_block_with_mirror", half_center_source, false)
	placed = editor.get("placed_blocks")
	if not _check(placed.has(half_center_source) and placed.has(half_center_reflection) and not placed.has(guard_left) and not placed.has(guard_right), "Colocar en un espejo centrado en 0.5 no debe salir de la pareja simétrica inmediata."):
		return
	var half_center_baseline_count := placed.size()
	editor.call("_place_block", guard_left, "minecraft:granite", {})
	editor.call("_place_block", guard_right, "minecraft:granite", {})
	editor.call("_reset_mirror_stroke_cells")
	editor.call("_mark_mirror_stroke_cells", half_center_source)
	if not _check(bool(editor.call("_mirror_stroke_cell_processed", half_center_source)) and bool(editor.call("_mirror_stroke_cell_processed", half_center_reflection)), "La pasada no marca los dos lados de una pareja de espejo centrada en 0.5."):
		return
	if not bool(editor.call("_mirror_stroke_cell_processed", half_center_reflection)):
		editor.call("_place_block_with_mirror", half_center_reflection, false)
	placed = editor.get("placed_blocks")
	if not _check(placed.size() == half_center_baseline_count + 2, "Al recorrer ambos lados de la pareja, la colocación no debe procesar bloques adicionales."):
		return
	var half_center_removed: int = editor.call("_remove_block_with_mirror", half_center_source)
	placed = editor.get("placed_blocks")
	if not _check(half_center_removed == 2 and not placed.has(half_center_source) and not placed.has(half_center_reflection) and placed.has(guard_left) and placed.has(guard_right), "Borrar el centro del espejo 0.5 debe eliminar únicamente la pareja reflejada, sin tocar las celdas vecinas."):
		return
	if not _check(int(editor.call("_remove_block_with_mirror", half_center_reflection)) == 0, "Borrar de nuevo desde el lado reflejado no debe eliminar nada adicional."):
		return
	for cleanup_pos in [guard_left, guard_right]:
		editor.call("_remove_block", cleanup_pos)
	editor.call("_reset_mirror_stroke_cells")
	editor.set("mirror_center", saved_mirror_center)
	editor.set("mirror_axes", saved_mirror_axes)

	print("TEST: brush-aware mass placement and undo")
	var mass_probe_positions: Array[Vector3i] = []
	for z in range(18, 20):
		for x in range(18, 21):
			var mass_probe := Vector3i(x, 0, z)
			var occupied_mass: Variant = editor.call("_find_block_in_cell", x, 0, z)
			if occupied_mass != null:
				editor.call("_remove_block", occupied_mass)
			mass_probe_positions.append(mass_probe)
	var mass_test_materials: Array[Dictionary] = [{"id":"minecraft:granite", "weight":100.0}]
	editor.set("active_brush", mass_test_materials)
	editor.set("brush_random", true)
	editor.set("mirror_axes", {"X":false, "Y":false, "Z":false})
	var mass_undo_before: int = (editor.get("undo_stack") as Array).size()
	editor.call("_begin_history_action")
	editor.call("_apply_mass_placement", Vector3i(18, 0, 18), Vector3i(20, 0, 19))
	placed = editor.get("placed_blocks")
	for mass_probe in mass_probe_positions:
		if not _check(placed.has(mass_probe) and str(placed[mass_probe].get("id", "")) == "minecraft:granite", "La colocación masiva no ha aplicado el material activo del pincel en todas las celdas."):
			return
	if not _check((editor.get("undo_stack") as Array).size() == mass_undo_before + 1, "La colocación masiva debe agruparse en una sola acción de deshacer."):
		return
	editor.call("_undo")
	placed = editor.get("placed_blocks")
	for mass_probe in mass_probe_positions:
		if not _check(not placed.has(mass_probe), "Deshacer no ha revertido toda la colocación masiva."):
			return
	editor.set("active_brush", [])
	editor.set("brush_random", false)
	print("TEST: vertical mass placement modes")
	for z in range(22, 25):
		for x in range(22, 25):
			for y in range(0, 6, 2):
				var existing_wall_cell: Variant = editor.call("_find_block_in_cell", x, y / 2, z)
				if existing_wall_cell != null:
					editor.call("_remove_block", existing_wall_cell)
	editor.call("_begin_history_action")
	editor.call("_apply_mass_placement", Vector3i(22, 0, 22), Vector3i(24, 0, 24), 3, "walls")
	placed = editor.get("placed_blocks")
	for wall_y in [0, 2, 4]:
		for wall_z in range(22, 25):
			for wall_x in range(22, 25):
				var edge_cell := wall_x == 22 or wall_x == 24 or wall_z == 22 or wall_z == 24
				if edge_cell and not _check(placed.has(Vector3i(wall_x, wall_y, wall_z)), "La colocación de paredes no ha creado el perímetro en todas las alturas."):
					return
	if not _check(not placed.has(Vector3i(23, 2, 23)), "El modo paredes ha rellenado el interior en lugar de dejarlo vacío."):
		return
	editor.call("_undo")
	placed = editor.get("placed_blocks")
	if not _check(not placed.has(Vector3i(22, 4, 22)), "Deshacer no ha revertido la estructura vertical completa."):
		return
	print("TEST: move and repeat selected pattern")
	var selection: Dictionary = {}
	selection[Vector3i(1,0,2)] = true
	editor.set("selected_blocks", selection)
	(editor.get("move_x_spin") as SpinBox).value = 5
	editor.call("_move_selection")
	placed = editor.get("placed_blocks")
	if not _check(placed.has(Vector3i(6,0,2)) and not placed.has(Vector3i(1,0,2)), "Mover selección no desplazó el bloque en X."):
		return
	(editor.get("repeat_x_spin") as SpinBox).value = 2
	editor.call("_repeat_selection")
	placed = editor.get("placed_blocks")
	if not _check(placed.has(Vector3i(7,0,2)), "Repetir patrón no clonó el patrón hacia X."):
		return

	print("PASS: catálogo, texturas, colocación, losas, escaleras, base vinculada/libre, .mroom, puertas, undo/redo y transformaciones.")
	editor.queue_free()
	quit(0)
