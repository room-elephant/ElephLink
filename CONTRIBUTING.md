# Contributing

Pull requests are welcome! For major changes, please open an issue first to discuss what you would like to change.

## Build from source

```bash
git clone https://github.com/Room-Elephant/ElephLink.git
cd ElephLink
mvn clean install
```

## Build the Docker image

The image builds the application itself, so it does not need a Maven build first. It compiles ElephLink to a native
binary with GraalVM, which takes a few minutes and up to 5 GB of memory.

```bash
docker build -t elephlink .
```

Run it with the environment variables described in the [README](README.md).

## Run the component tests

The component tests start the Docker image next to a fake Cloudflare and need Docker. They are not part of
`mvn clean install`. Pull requests run them on a JVM image, which builds faster:

```bash
docker build -f Dockerfile.jvm -t elephlink:jvm .
mvn verify -Pcomponent
```

Releases run them on the native image:

```bash
docker build -t elephlink:native .
mvn verify -Pcomponent -Delephlink.image=elephlink:native
```

## Update the native-image metadata

GraalVM needs a list of the classes and resources that ElephLink and its libraries load by name. The component tests
record it, and a pull request fails when the committed file is out of date, usually after a dependency update.
Regenerate it and commit the result:

```bash
docker build -f Dockerfile.jvm -t elephlink:jvm .
mvn verify -Pcomponent \
  -Delephlink.metadata.dir=src/main/resources/META-INF/native-image/com.roomelephant/elephlink
```

The file only covers code that the component tests run. Add a component test when a new feature loads classes by name.
