package pipeline.criticality_subsystem;

public enum GraphModel {
	Fields,
	DDG,
	DDG_CD,
	base_RISC,
	base_RISC_MemModel,
	base_RISC_MemModel_PBP,
	base_RISC_MemModel_PBP_cacheModel,
	base_RISC_MemModel_PBP_cacheModel_CD,
	base_RISC_MemModel_PBP_cacheModel_CD_FU,
	Lebeck_fifo_head,
	Lebeck_fifo_oldest,
	Lebeck_singleDependent,
	Lebeck_multipleDependent,
	Srikanth_3Criteria,
	Simanthika_directConsumers,
	Eric_QOLD,
	Eric_ALOLD,
}
