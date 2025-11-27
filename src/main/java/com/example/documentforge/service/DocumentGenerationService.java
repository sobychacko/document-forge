package com.example.documentforge.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.anthropic.SkillsResponseHelper;
import org.springframework.ai.anthropic.api.AnthropicApi;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Service;

import com.example.documentforge.model.DocumentType;
import com.example.documentforge.model.GenerationRequest;
import com.example.documentforge.model.GenerationResult;
import com.example.documentforge.model.GenerationResult.GeneratedFile;

/**
 * Service for generating documents using Claude Skills.
 */
@Service
public class DocumentGenerationService {

	private static final Logger logger = LoggerFactory.getLogger(DocumentGenerationService.class);

	private final AnthropicChatModel chatModel;
	private final AnthropicApi anthropicApi;

	// In-memory storage for generation history (session-based in real app)
	private final Map<String, GenerationResult> history = new ConcurrentHashMap<>();

	public DocumentGenerationService(AnthropicChatModel chatModel, AnthropicApi anthropicApi) {
		this.chatModel = chatModel;
		this.anthropicApi = anthropicApi;
	}

	/**
	 * Generate a document using Claude Skills.
	 */
	public GenerationResult generate(GenerationRequest request) {
		String id = UUID.randomUUID().toString();
		logger.info("Generating {} document with id: {}", request.documentType(), id);

		try {
			// Build the prompt with skill-specific instructions
			String enhancedPrompt = buildEnhancedPrompt(request);

			// Configure options with the appropriate skill
			AnthropicChatOptions options = AnthropicChatOptions.builder()
					.anthropicSkill(request.documentType().getSkill())
					.maxTokens(8192)
					.build();

			Prompt prompt = new Prompt(List.of(new UserMessage(enhancedPrompt)), options);

			// Call Claude with Skills
			ChatResponse response = chatModel.call(prompt);

			String responseText = response.getResult().getOutput().getText();
			logger.debug("Response text: {}", responseText);

			// Extract file IDs from the response
			List<String> fileIds = SkillsResponseHelper.extractFileIds(response);
			logger.info("Extracted {} file(s) from response", fileIds.size());

			// Get file metadata for each file
			List<GeneratedFile> files = new ArrayList<>();
			for (String fileId : fileIds) {
				try {
					AnthropicApi.FileMetadata metadata = anthropicApi.getFileMetadata(fileId);
					files.add(new GeneratedFile(
							fileId,
							metadata.filename(),
							metadata.size(),
							metadata.mimeType()
					));
					logger.info("File: {} ({} bytes)", metadata.filename(), metadata.size());
				}
				catch (Exception e) {
					logger.warn("Failed to get metadata for file {}: {}", fileId, e.getMessage());
				}
			}

			GenerationResult result = GenerationResult.success(id, request.documentType(),
					request.prompt(), responseText, files);

			// Store in history
			history.put(id, result);

			return result;
		}
		catch (Exception e) {
			logger.error("Failed to generate document: {}", e.getMessage(), e);
			GenerationResult result = GenerationResult.failure(id, request.documentType(),
					request.prompt(), e.getMessage());
			history.put(id, result);
			return result;
		}
	}

	/**
	 * Download a file by its ID.
	 */
	public byte[] downloadFile(String fileId) {
		logger.info("Downloading file: {}", fileId);
		return anthropicApi.downloadFile(fileId);
	}

	/**
	 * Get file metadata.
	 */
	public AnthropicApi.FileMetadata getFileMetadata(String fileId) {
		return anthropicApi.getFileMetadata(fileId);
	}

	/**
	 * Get generation history.
	 */
	public List<GenerationResult> getHistory() {
		return new ArrayList<>(history.values());
	}

	/**
	 * Get a specific generation result.
	 */
	public GenerationResult getResult(String id) {
		return history.get(id);
	}

	/**
	 * Clear history.
	 */
	public void clearHistory() {
		history.clear();
	}

	/**
	 * Build an enhanced prompt with document-type-specific instructions.
	 */
	private String buildEnhancedPrompt(GenerationRequest request) {
		String typeInstruction = switch (request.documentType()) {
			case XLSX -> "Create an Excel spreadsheet (.xlsx file) with the following requirements. " +
					"Use appropriate formatting, formulas where relevant, and organize data clearly. ";
			case PPTX -> "Create a PowerPoint presentation (.pptx file) with the following requirements. " +
					"Use a professional design, clear slide titles, and organized content. ";
			case DOCX -> "Create a Word document (.docx file) with the following requirements. " +
					"Use proper formatting, headings, and professional layout. ";
			case PDF -> "Create a PDF document with the following requirements. " +
					"Ensure professional formatting and clear organization. ";
		};

		return typeInstruction + request.prompt();
	}

}
