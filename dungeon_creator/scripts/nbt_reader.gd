extends RefCounted

var _bytes: PackedByteArray = PackedByteArray()
var _offset := 0

func parse_file(path: String) -> Dictionary:
	if not FileAccess.file_exists(path):
		return {"error":"El archivo no existe."}
	var raw := FileAccess.get_file_as_bytes(path)
	if raw.size() < 3:
		return {"error":"El archivo NBT está vacío o incompleto."}
	if raw[0] == 31 and raw[1] == 139:
		_bytes = raw.decompress_dynamic(-1, FileAccess.COMPRESSION_GZIP)
	else:
		_bytes = raw
	if _bytes.is_empty():
		return {"error":"No se pudo descomprimir el NBT GZIP."}
	_offset = 0
	var root_type := _read_u8()
	if root_type != 10:
		return {"error":"La raíz del NBT no es un TAG_Compound."}
	_read_string()
	var root: Variant = _read_payload(10)
	if not (root is Dictionary):
		return {"error":"El NBT no contiene una estructura válida."}
	return {"root":root}

func _read_u8() -> int:
	if _offset >= _bytes.size():
		return 0
	var value := int(_bytes[_offset])
	_offset += 1
	return value

func _read_u16() -> int:
	var value := (_read_u8() << 8) | _read_u8()
	return value

func _read_i32() -> int:
	var value := (_read_u8() << 24) | (_read_u8() << 16) | (_read_u8() << 8) | _read_u8()
	if value >= 2147483648:
		value -= 4294967296
	return value

func _read_i64() -> int:
	var high := _read_i32()
	var low := (_read_u8() << 24) | (_read_u8() << 16) | (_read_u8() << 8) | _read_u8()
	return (high << 32) | low

func _read_string() -> String:
	var length := _read_u16()
	if length <= 0:
		return ""
	var end := mini(_offset + length, _bytes.size())
	var result := _bytes.slice(_offset, end).get_string_from_utf8()
	_offset = end
	return result

func _read_payload(tag_type: int) -> Variant:
	match tag_type:
		0:
			return null
		1:
			var value := _read_u8()
			return value - 256 if value >= 128 else value
		2:
			var value := _read_u16()
			return value - 65536 if value >= 32768 else value
		3:
			return _read_i32()
		4:
			return _read_i64()
		5:
			_skip_bytes(4)
			return 0.0
		6:
			_skip_bytes(8)
			return 0.0
		7:
			var count := maxi(0, _read_i32())
			var result := _bytes.slice(_offset, mini(_offset + count, _bytes.size()))
			_offset += count
			return result
		8:
			return _read_string()
		9:
			var element_type := _read_u8()
			var count := clampi(_read_i32(), 0, 1000000)
			var items: Array = []
			for i in range(count):
				items.append(_read_payload(element_type))
			return items
		10:
			var compound: Dictionary = {}
			var guard := 0
			while _offset < _bytes.size() and guard < 100000:
				guard += 1
				var child_type := _read_u8()
				if child_type == 0:
					break
				var child_name := _read_string()
				compound[child_name] = _read_payload(child_type)
			return compound
		11:
			var int_count := clampi(_read_i32(), 0, 1000000)
			var integers: Array[int] = []
			for i in range(int_count):
				integers.append(_read_i32())
			return integers
		12:
			var long_count := clampi(_read_i32(), 0, 1000000)
			for i in range(long_count):
				_read_i64()
			return []
	return null

func _skip_bytes(count: int) -> void:
	_offset = mini(_offset + count, _bytes.size())
