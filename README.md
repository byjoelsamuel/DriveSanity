# DriveSanity

Live driving data on your phone and on your car's Android Auto screen: speed, braking,
g-force, RPM, gear, fuel economy and engine temperatures.

![The 0–60 screen, with sample data](docs/launch-screen.png)

## Install

**[Download DriveSanity.apk](https://github.com/byjoelsamuel/DriveSanity/releases/latest/download/DriveSanity.apk)**
(open this link on your phone), open it, tap **Install**, and allow location. That's all for the phone.

For the car screen too, you need **Shizuku** (a helper app you start once). Then tap **Enable for Android Auto**
on Home and DriveSanity installs itself so Android Auto lists it.
[Full steps and fixes](docs/guide/install.md).

## Find your way around

The guide is split into short pages. [Open the interactive map](docs/map.html) (download the repo or
view it with Pages: click a dot to open its page), or pick from the diagram or list.

```mermaid
graph LR
  A((DriveSanity)) --> S[Set up]
  A --> C[Screens]
  A --> D[Car data]
  A --> T[Trips]
  A --> K[Know more]
  S --> install[Install] & first[First drive] & updates[Updates]
  C --> screens[Screens] & sixty[0–60] & map[Map] & startup[Startup]
  D --> obd[OBD2] & car[Your car] & pedal[Throttle] & fuel[Fuel and tires] & alerts[Alerts]
  T --> trips[Trips] & share[Sharing] & demo[Demo]
  K --> know[Things to know] & dev[Developers]
```

| Set up | Screens | Car data | Trips | Know more |
| --- | --- | --- | --- | --- |
| [Install](docs/guide/install.md) | [Screens](docs/guide/screens.md) | [OBD2](docs/guide/obd2.md) | [Trips](docs/guide/trips.md) | [Things to know](docs/guide/things-to-know.md) |
| [First drive](docs/guide/first-drive.md) | [0–60](docs/guide/zero-to-sixty.md) | [Your car](docs/guide/your-car.md) | [Sharing](docs/guide/sharing.md) | [For developers](docs/guide/developers.md) |
| [Updates](docs/guide/updates.md) | [Map](docs/guide/map.md) | [Throttle and pedal](docs/guide/throttle-pedal.md) | [Demo mode](docs/guide/demo.md) | |
| | [Startup](docs/guide/startup.md) | [Fuel, tires and economy](docs/guide/fuel-tires-economy.md) | | |
| | | [Alerts](docs/guide/alerts.md) | | |

Nothing here has been verified in a real car unless the guide says so. Keep your eyes on the road.
