package com.datashifter.pipeline.services;

import com.datashifter.connector.factories.ConnectorFactory;
import com.datashifter.connector.repositories.ConnectionRepository;
import com.datashifter.connector.spi.interfaces.DatabaseConnector;
import com.datashifter.pipeline.repositories.PipelineRepository;
import com.datashifter.pipeline.services.implementations.MappingService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
abstract class MappingServiceValidationTestBase {

    @Mock
    protected PipelineRepository pipelineRepository;
    @Mock
    protected ConnectorFactory connectorFactory;
    @Mock
    protected ConnectionRepository connectionRepository;
    @Mock
    protected DatabaseConnector databaseConnector;

    protected MappingService mappingService;
    protected final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mappingService = new MappingService(pipelineRepository, connectorFactory, connectionRepository, objectMapper);
    }
}
