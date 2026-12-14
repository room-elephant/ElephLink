# Contributing

Pull requests are welcome! For major changes, please open an issue first to discuss what you would like to change.

## Build from source

```bash
git clone https://github.com/Room-Elephant/ElephLink.git
cd ElephLink
mvn clean install
```

## Build the Docker image

The image builds the application itself, so it does not need a Maven build first.

```bash
docker build -t elephlink .
```

Run it with the environment variables described in the [README](README.md).
