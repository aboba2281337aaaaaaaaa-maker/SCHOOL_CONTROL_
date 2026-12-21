import json
import os
from pathlib import Path

from kivy.app import App
from kivy.uix.boxlayout import BoxLayout
from kivy.uix.label import Label
from kivy.uix.button import Button

from schedule_data import WEEKLY_SCHEDULE


def write_schedule(directory):
    os.makedirs(directory, exist_ok=True)
    target = os.path.join(directory, "school_schedule.json")
    temp = target + ".tmp"
    with open(temp, "w", encoding="utf-8") as f:
        json.dump(WEEKLY_SCHEDULE, f, ensure_ascii=False)
    os.replace(temp, target)
    return target


def notify_widget():
    try:
        from jnius import autoclass
        PythonActivity = autoclass("org.kivy.android.PythonActivity")
        Intent = autoclass("android.content.Intent")
        activity = PythonActivity.mActivity
        intent = Intent("com.carter.schoolcontrol.REFRESH_WIDGET")
        intent.setPackage(activity.getPackageName())
        activity.sendBroadcast(intent)
        return True
    except Exception:
        # Desktop preview has no Android widget receiver.
        return False


class SchoolControlApp(App):
    def build(self):
        layout = BoxLayout(orientation="vertical", padding=24, spacing=16)
        layout.add_widget(Label(
            text="[b]SCHOOL CONTROL[/b]\nРасписание 5Б • корпус 1",
            markup=True, font_size="24sp", size_hint_y=None, height="100dp"
        ))
        self.status = Label(
            text="Подготавливаю расписание…",
            font_size="17sp"
        )
        layout.add_widget(self.status)

        btn = Button(text="Обновить виджет", size_hint_y=None, height="54dp")
        btn.bind(on_release=lambda *_: self.refresh())
        layout.add_widget(btn)

        layout.add_widget(Label(
            text="Виджет добавляется отдельно через меню «Виджеты» "
                 "на главном экране Android.",
            font_size="14sp"
        ))
        self.refresh()
        return layout

    def refresh(self):
        try:
            from jnius import autoclass
            PythonActivity = autoclass("org.kivy.android.PythonActivity")
            folder = str(PythonActivity.mActivity.getFilesDir().getAbsolutePath())
        except Exception:
            folder = str(Path(__file__).parent / "local_data")

        path = write_schedule(folder)
        sent = notify_widget()
        self.status.text = (
            "Расписание сохранено.\n"
            + ("Виджет получил обновление." if sent
               else "Откройте приложение на Android, чтобы обновить виджет.")
            + "\nФайл: " + os.path.basename(path)
        )


if __name__ == "__main__":
    SchoolControlApp().run()
