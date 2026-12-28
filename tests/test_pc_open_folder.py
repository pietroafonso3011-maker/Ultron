from pathlib import Path

from ultron.server import pc_control


def test_open_folder_resolves_relative_path_inside_home(monkeypatch, tmp_path):
    folder = tmp_path / "Documents"
    folder.mkdir()
    opened = []
    monkeypatch.setattr(pc_control.Path, "home", lambda: tmp_path)
    monkeypatch.setattr(pc_control, "open_path", opened.append)

    result = pc_control.run("open_folder", {"path": "Documents"}, "open my Documents folder")

    assert result == f"Opened the folder Documents on this PC."
    assert opened == [str(folder.resolve())]


def test_open_folder_rejects_missing_path(monkeypatch, tmp_path):
    monkeypatch.setattr(pc_control.Path, "home", lambda: tmp_path)
    opened = []
    monkeypatch.setattr(pc_control, "open_path", opened.append)

    result = pc_control.run("open_folder", {"path": "does-not-exist"}, "open folder")

    assert result == "I couldn't find that folder on this PC."
    assert opened == []


def test_open_folder_rejects_files(monkeypatch, tmp_path):
    file = tmp_path / "notes.txt"
    file.write_text("hello")
    monkeypatch.setattr(pc_control.Path, "home", lambda: tmp_path)
    opened = []
    monkeypatch.setattr(pc_control, "open_path", opened.append)

    result = pc_control.run("open_folder", {"path": str(file)}, "open folder")

    assert result == "That path exists, but it isn't a folder."
    assert opened == []
