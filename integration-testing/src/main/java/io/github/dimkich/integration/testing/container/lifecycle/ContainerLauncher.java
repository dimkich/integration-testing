package io.github.dimkich.integration.testing.container.lifecycle;

import com.github.dockerjava.api.model.Capability;
import com.github.dockerjava.api.model.HostConfig;
import io.github.dimkich.integration.testing.container.ContainerProperties;
import io.github.dimkich.integration.testing.container.ContainerProperties.CopyFileProperties;
import io.github.dimkich.integration.testing.container.ContainerProperties.MountVolume;
import io.github.dimkich.integration.testing.container.ContainerProperties.TmpFs.TmpFsMount;
import io.github.dimkich.integration.testing.date.time.LibFakeTimeContainerConfigurer;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.output.OutputFrame;
import org.testcontainers.containers.output.Slf4jLogConsumer;
import org.testcontainers.images.ImagePullPolicy;
import org.testcontainers.images.PullPolicy;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Creates and starts a container from the common connection settings.
 * <p>
 * The class owns the generic part of the container lifecycle: image resolution, common settings
 * and startup. A module only describes its image defaults, ports, environment, command and
 * readiness check.
 */
@Slf4j
@UtilityClass
public class ContainerLauncher {

    /**
     * Resolves the Docker image of a container.
     * <p>
     * A custom image is marked as a compatible substitute for the module default, so a module can
     * still use its own startup presets. When the default is missing, the custom image is used as
     * is; when both are missing, the configuration is invalid.
     *
     * @param properties container settings
     * @return resolved image with the configured tag
     */
    public static DockerImageName getDockerImageName(ContainerProperties properties) {
        String customImageName = properties.getDockerImage();
        String defaultDockerImageName = properties.getDefaultDockerImage();
        if (null == customImageName && null == defaultDockerImageName) {
            throw new IllegalStateException("Set container.docker-image for the connection: "
                    + "the module has no default Docker image.");
        }
        if (null == customImageName) {
            return setupImage(defaultDockerImageName, properties);
        }
        DockerImageName customImage = setupImage(customImageName, properties);
        if (null == defaultDockerImageName) {
            return customImage;
        }
        DockerImageName defaultImage = DockerImageName.parse(defaultDockerImageName);
        log.warn("Custom Docker image {} configured for the container. It may not be compatible "
                + "with the default Docker image {}.", customImage, defaultImage);
        return customImage.asCompatibleSubstituteFor(defaultImage);
    }

    /**
     * Applies the common container settings and starts the container.
     * <p>
     * The module-specific settings are applied before this method, so the common {@code env} and
     * {@code command} settings override the module defaults.
     *
     * @param container  not started container
     * @param properties container settings
     * @param logger     logger used for startup messages
     */
    public static void configureCommonsAndStart(GenericContainer<?> container,
                                                ContainerProperties properties,
                                                Logger logger) {
        if (properties.isFaketime() && properties.isReuseContainer()) {
            throw new IllegalStateException("container.faketime cannot be combined with "
                    + "container.reuse-container: a reused container cannot share the IPC namespace "
                    + "of a newly started libfaketime-server");
        }
        logger.info("Starting container with Docker image: {}", container.getDockerImageName());
        GenericContainer<?> updatedContainer = container
                .withStartupTimeout(properties.getTimeoutDuration())
                .withReuse(properties.isReuseContainer())
                .withLogConsumer(containerLogsConsumer(logger))
                .withImagePullPolicy(resolveImagePullPolicy(properties))
                .withEnv(properties.getEnv())
                .withLabels(properties.getLabel());

        if (!properties.getTmpFs().getMounts().isEmpty()) {
            Map<String, String> tmpFsMapping = properties.getTmpFs().getMounts().stream()
                    .collect(Collectors.toMap(TmpFsMount::getFolder, TmpFsMount::getOptions));
            updatedContainer = updatedContainer.withTmpFs(tmpFsMapping);
        }

        for (CopyFileProperties fileToCopy : properties.getFilesToInclude()) {
            MountableFile mountableFile =
                    MountableFile.forClasspathResource(fileToCopy.getClasspathResource());
            updatedContainer = updatedContainer.withCopyFileToContainer(mountableFile,
                    fileToCopy.getContainerPath());
        }

        for (MountVolume mountVolume : properties.getMountVolumes()) {
            updatedContainer.addFileSystemBind(mountVolume.getHostPath(),
                    mountVolume.getContainerPath(), mountVolume.getMode());
        }

        for (Capability capability : properties.getCapabilities()) {
            updatedContainer = updatedContainer.withCreateContainerCmdModifier(cmd -> {
                HostConfig hostConfig = cmd.getHostConfig();
                if (null == hostConfig) {
                    hostConfig = new HostConfig();
                    cmd.withHostConfig(hostConfig);
                }
                hostConfig.withCapAdd(capability);
            });
        }

        if (null != properties.getCommand()) {
            updatedContainer = updatedContainer.withCommand(properties.getCommand());
        }
        if (properties.isAttachContainerLog()) {
            updatedContainer = updatedContainer.withLogConsumer(
                    new Slf4jLogConsumer(log, true).withPrefix(container.getDockerImageName()));
        }

        if (properties.isFaketime()) {
            LibFakeTimeContainerConfigurer.applyTo(updatedContainer);
        }

        startAndLogTime(updatedContainer, logger);
    }

    private static DockerImageName setupImage(String imageName, ContainerProperties properties) {
        DockerImageName image = DockerImageName.parse(imageName);
        if (null != properties.getDockerImageVersion()) {
            image = image.withTag(properties.getDockerImageVersion());
        }
        return image;
    }

    private static ImagePullPolicy resolveImagePullPolicy(ContainerProperties properties) {
        return properties.isUsePullAlwaysPolicy()
                ? PullPolicy.alwaysPull() : PullPolicy.defaultPolicy();
    }

    private static Consumer<OutputFrame> containerLogsConsumer(Logger logger) {
        return outputFrame -> logger.debug(outputFrame.getUtf8String());
    }

    private static void startAndLogTime(GenericContainer<?> container, Logger logger) {
        Instant startTime = Instant.now();
        container.start();
        long startupTime = Duration.between(startTime, Instant.now()).toSeconds();
        logger.info("{} startup time is {} seconds", container.getDockerImageName(), startupTime);
    }
}
