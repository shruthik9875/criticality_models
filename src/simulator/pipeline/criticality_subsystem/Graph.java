package pipeline.criticality_subsystem;

import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Map.Entry;



import config.SimulationConfig;
import config.SystemConfig;
import generic.Core;
import generic.Instruction;
import generic.OperationType;
import main.ArchitecturalComponent;
import generic.OperandType;
import generic.Operand;
import pipeline.outoforder.IWEntry;
import pipeline.outoforder.OutOrderExecutionEngine;
import pipeline.outoforder.RenameLogic;
import pipeline.outoforder.ReorderBufferEntry;

public class Graph {
	
	public GraphModel graphModel;
	public int windowSize;
	public int shiftValue;
	Node nodes[];
	int edges[][];
	
	Core containingCore;
	long coreStepSize;
	int decodeWidth;
	int commitWidth;
	int iCacheLatency;
	int ROBSize;
	
	int insertCounter;
	ArrayList<Long> SlackCounts = new ArrayList<Long>();
	ArrayList<Double> weightedVMR = new ArrayList<Double>();//based on dynamic instances
	ArrayList<Integer> pcDynamicInstances = new ArrayList<Integer>();
	HashMap<Long, SlackCounters> slackCountsForDump;
	int slideCount;
	
	Map<Integer, Integer> IncomingPathLoadTable = new HashMap<Integer, Integer>();
	Map<Integer, Integer> OutgoingPathLoadTable = new HashMap<Integer, Integer>();
	Map<Integer, Boolean> VisitedAncestors = new HashMap<Integer, Boolean>();
	Map<Integer, Boolean> VisitedDescendants = new HashMap<Integer, Boolean>();
	
	public long numberOfCriticalNodes;
	public long numberOfCriticalENodes;
	public long numberOfDDLastArrivingNodes;
	public long numberOfDDCriticalNodes;
	public long numberOfEDLastArrivingNodes;
	public long numberOfEDCriticalNodes;
	public long numberOfCDLastArrivingNodes;
	public long numberOfCDCriticalNodes;
	public long numberOfEELastArrivingNodes;
	public long numberOfEECriticalNodes;
	public long numberOfCCLastArrivingNodes;
	public long numberOfCCCriticalNodes;
	public long edgewiseCriticalCounts[];
	public FileWriter ENodeSlack0File;
	public FileWriter ENodeSlackL2File;
	public FileWriter AnyNodeSlack0File;
	public FileWriter AnyNodeSlackL2File;
	
	public long numLoads_total;
	public long numCriticalLoads_total;
	public long numCriticalLoadsPredictedCorrectly_total;
	public long numCriticalLoadsPredictedIncorrectly_total;
	public long numNonCriticalLoadsPredictedCorrectly_total;
	public long numNonCriticalLoadsPredictedIncorrectly_total;
	
	public long numLoads_wentToCache;
	public long numCriticalLoads_wentToCache;
	public long numCriticalLoadsPredictedCorrectly_wentToCache;
	public long numCriticalLoadsPredictedIncorrectly_wentToCache;
	public long numNonCriticalLoadsPredictedCorrectly_wentToCache;
	public long numNonCriticalLoadsPredictedIncorrectly_wentToCache;
	
	public int startIndex, endIndex, increment;
	public static FileWriter loadDetailsLogger;
	
	public Graph(GraphModel graphModel, int windowSize, Core containingCore)
	{
		this.graphModel = graphModel;
		
		this.containingCore = containingCore;
		this.coreStepSize = containingCore.getStepSize();
		this.decodeWidth = containingCore.getDecodeWidth();
		this.commitWidth = containingCore.getRetireWidth();
		this.iCacheLatency = containingCore.getCoreConfig().getICacheLatency();
		this.ROBSize = containingCore.getCoreConfig().ROBSize;
		
		if(graphModel == GraphModel.Fields)
		{
			this.windowSize = 3*windowSize;
			this.shiftValue = 3*ROBSize;
			startIndex = this.shiftValue+1 ;
			increment = 3;
			endIndex = startIndex + this.shiftValue;
		}
		else if (graphModel == GraphModel.Simanthika_directConsumers || graphModel == GraphModel.Eric_ALOLD || graphModel == GraphModel.Eric_QOLD)
		{
			this.windowSize = windowSize;
			this.shiftValue = ROBSize;
			startIndex=0;
			increment =1;
			endIndex = startIndex + this.shiftValue;
		}
		else
		{
			this.windowSize = windowSize;
			this.shiftValue = ROBSize;
			startIndex = this.shiftValue;
			increment = 1;
			endIndex = startIndex + this.shiftValue;
		}
		
		nodes = new Node[this.windowSize];
		for(int i = 0; i < this.windowSize; i++)
		{
			nodes[i] = new Node();
		}
		//	nodes[i].robEntry.setInstruction(new Instruction());
		edges = new int[this.windowSize][];
		for(int i = 0; i < this.windowSize; i++)
		{
			edges[i] = new int[this.windowSize];
			for(int j = 0; j < this.windowSize; j++)
			{
				edges[i][j] = -1;
			}
		}
		
		this.containingCore = containingCore;
		this.coreStepSize = containingCore.getStepSize();
		this.decodeWidth = containingCore.getDecodeWidth();
		this.commitWidth = containingCore.getRetireWidth();
		this.iCacheLatency = containingCore.getCoreConfig().getICacheLatency();
		this.ROBSize = containingCore.getCoreConfig().ROBSize;
		
		insertCounter = 0;
		
		
		
		if(containingCore.getCoreConfig().criticalityDump || containingCore.getCoreConfig().DispersionIndex)
			slackCountsForDump = new HashMap<Long, SlackCounters>();
		//System.out.println("@graph"+containingCore.getCoreConfig().LogPerLoadSummaries);
		if(containingCore.getCoreConfig().LogPerLoadSummaries==true)
		{
			try {
				loadDetailsLogger = new FileWriter(containingCore.getCoreConfig().PerLoadSummaryFile);
			} catch (IOException e) {
				e.printStackTrace();
			}
		}
		
//		Below code was added on April 25/22
		if(containingCore.getCoreConfig().criticalityBitVector)
		{
			try {
				StringBuilder dumpfilename = new StringBuilder();
				dumpfilename.append(SimulationConfig.outputFileName);
				dumpfilename.append("_ENodeSlack0.txt");				
				ENodeSlack0File = new FileWriter(dumpfilename.toString());
				
				dumpfilename = new StringBuilder();
				dumpfilename.append(SimulationConfig.outputFileName);
				dumpfilename.append("_ENodeSlackL2.txt");				
				ENodeSlackL2File = new FileWriter(dumpfilename.toString());
				
				dumpfilename = new StringBuilder();
				dumpfilename.append(SimulationConfig.outputFileName);
				dumpfilename.append("_AnyNodeSlack0.txt");				
				AnyNodeSlack0File = new FileWriter(dumpfilename.toString());
				
				dumpfilename = new StringBuilder();
				dumpfilename.append(SimulationConfig.outputFileName);
				dumpfilename.append("_AnyNodeSlackL2.txt");				
				AnyNodeSlackL2File = new FileWriter(dumpfilename.toString());
			} catch (IOException e) {
				System.err.println("criticality bit vector dump: file write error");
			}				
		}
		
		//Apportioning strategy: OracleExperiment
		concernedCacheLatency = -1;
		if(SystemConfig.cacheLevelAtWhichOracleExperimentIsDone == 1)
			concernedCacheLatency = (int)(containingCore.getCoreConfig().coreCacheList.get(2).readLatency);
		if(SystemConfig.cacheLevelAtWhichOracleExperimentIsDone == 2)
			concernedCacheLatency = (int)(SystemConfig.sharedCacheConfigs.get(0).readLatency);
		if(SystemConfig.cacheLevelAtWhichOracleExperimentIsDone == 3)
			concernedCacheLatency = SystemConfig.mainMemoryLatency;
	}
	
	int graphSnapShotCounter = 0;
	public void slideWindow()
	{
		if(containingCore.getCoreConfig().graphSnapshot)
		{
			slideCount++;
			if(slideCount % 4000 == 0) //roughly 7M instructions when ROB size = 351
			{
				graphSnapshot();
				System.out.println("graph printed");
			}
			
		}
		
		
		for(int i = 0; i < windowSize - shiftValue; i++)
		{
			nodes[i].robEntry.copy(nodes[i+shiftValue].robEntry);
			nodes[i].weight = nodes[i+shiftValue].weight;
		}
		insertCounter = windowSize - shiftValue;
		
		for(int i = 0; i < this.windowSize; i++)
		{
			for(int j = 0; j < this.windowSize; j++)
			{
				edges[i][j] = -1;
			}

			nodes[i].ASAPSchedule = -1;
			nodes[i].localALAPSchedule = Integer.MAX_VALUE;
			nodes[i].globalALAPSchedule = Integer.MAX_VALUE;
			nodes[i].localSlack = -1;
			nodes[i].globalSlack = -1;
			nodes[i].apportionedSlack = -1;
			nodes[i].sumAncestorsDescendants = Integer.MAX_VALUE;
			nodes[i].delayImpact = Float.MAX_VALUE;
			nodes[i].delayInduced = false;
		}
	}
	
	public void insert(ReorderBufferEntry newEntry)
	{
		
		nodes[insertCounter].robEntry.copy(newEntry);
		
		OperationType op = nodes[insertCounter].robEntry.getInstruction().getOperationType();
		
		//class 1 : node weight approximated to 1 with load & branch exceptions
		
		//1A: all nodes weight =1 including load & branch
		if(graphModel == GraphModel.DDG_NP || graphModel == GraphModel.DDG_PBP ||
				graphModel == GraphModel.DDG_MemModel_NP ||graphModel == GraphModel.DDG_MemModel_PBP )
		{
			nodes[insertCounter].weight = 1;
		}
		//1B: all nodes weight =1 including branch & load weight based on simulation
		if(graphModel == GraphModel.DDG_CacheModel_NP || graphModel == GraphModel.DDG_CacheModel_PBP ||
				graphModel == GraphModel.DDG_MemModel_CacheModel_NP ||graphModel == GraphModel.DDG_MemModel_CacheModel_PBP)
		{
			if(op == OperationType.load )
			{
				nodes[insertCounter].weight = (int)((nodes[insertCounter].robEntry.executionCompleteTime - nodes[insertCounter].robEntry.issueTime)/coreStepSize);
			}
			else
			{
				nodes[insertCounter].weight = 1;
			}
		}
		//1C: all nodes weight =1 including load & branch weight based on simulation
		if(graphModel == GraphModel.DDG_RBP || graphModel == GraphModel.DDG_MemModel_RBP)
		{
			if(op == OperationType.branch )
			{
				nodes[insertCounter].weight = (int)((nodes[insertCounter].robEntry.executionCompleteTime - nodes[insertCounter].robEntry.issueTime)/coreStepSize);
			}
			else
			{
				nodes[insertCounter].weight = 1;
			}
		}
		//1D: all nodes weight =1 , load & branch weight based on simulation
		if(graphModel == GraphModel.DDG_CacheModel_RBP || graphModel == GraphModel.DDG_MemModel_CacheModel_RBP)
		{
			if(op == OperationType.branch ||op == OperationType.load  )
			{
				nodes[insertCounter].weight = (int)((nodes[insertCounter].robEntry.executionCompleteTime - nodes[insertCounter].robEntry.issueTime)/coreStepSize);
			}
			else
			{
				nodes[insertCounter].weight = 1;
			}
		}

		
		
		
		//class 2: node weight is FU execution time, load =6 & branch =1
		
		if(config.CoreConfig.graphModel==GraphModel.base_RISC_NP || config.CoreConfig.graphModel==GraphModel.base_RISC_PBP || config.CoreConfig.graphModel==GraphModel.base_RISC_RBP ||
		config.CoreConfig.graphModel==GraphModel.base_RISC_MemModel_NP || config.CoreConfig.graphModel==GraphModel.base_RISC_MemModel_PBP || config.CoreConfig.graphModel==GraphModel.base_RISC_MemModel_RBP ||
		config.CoreConfig.graphModel==GraphModel.base_RISC_CacheModel_NP || config.CoreConfig.graphModel==GraphModel.base_RISC_CacheModel_PBP || config.CoreConfig.graphModel==GraphModel.base_RISC_CacheModel_RBP ||
		config.CoreConfig.graphModel==GraphModel.base_RISC_MemModel_CacheModel_NP || config.CoreConfig.graphModel==GraphModel.base_RISC_MemModel_CacheModel_PBP ||config.CoreConfig.graphModel==GraphModel.base_RISC_MemModel_CacheModel_RBP  		
		)
		{
			switch(op)
			{
			case integerALU:
			{
				nodes[insertCounter].weight = 1;
				break;
			}
			case integerMul:
			{
				nodes[insertCounter].weight = 4;
				break;
			}
			case integerDiv:
			{
				nodes[insertCounter].weight = 50;
				break;
			}
			case floatALU:
			{
				nodes[insertCounter].weight = 3;
				break;
			}
			case floatMul:
			{
				nodes[insertCounter].weight = 5;
				break;
			}
			case floatDiv:
			{
				nodes[insertCounter].weight = 14;
				break;
			}
			case integerVectorALU:
			{
				nodes[insertCounter].weight = 1;
				break;
			}
			case integerVectorMul:
			{
				nodes[insertCounter].weight = 5;
				break;
			}
			case floatVectorALU:
			{
				nodes[insertCounter].weight = 1;
				break;
			}
			case floatVectorMul:
			{
				nodes[insertCounter].weight = 5;
				break;
			}
			case FMA:
			{
				nodes[insertCounter].weight = 4;
				break;
			}
			case AES:
			{
				nodes[insertCounter].weight = 4;
				break;
			}
			case vectorString:
			{
				nodes[insertCounter].weight = 9;
				break;
			}
			case bitScan:
			{
				nodes[insertCounter].weight = 3;
				break;
			}
			case vectorShuffle:
			{
				nodes[insertCounter].weight = 1;
				break;
			}
			case LEA:
			{
				nodes[insertCounter].weight = 3;
				break;
			}
			case loadAGU:
			{
				nodes[insertCounter].weight = 1;
				break;
			}
			case storeAGU:
			{
				nodes[insertCounter].weight = 1;
				break;
			}
			case store:
			{
				nodes[insertCounter].weight = 1;
				break;
			}
			} 	    		    	
		}
		//2A: all node weight is FU execution time, load =6 & branch =1
		if(graphModel == GraphModel.base_RISC_NP || graphModel == GraphModel.base_RISC_PBP || 
		graphModel == GraphModel.base_RISC_MemModel_NP || graphModel == GraphModel.base_RISC_MemModel_PBP )
		{
			switch(op)
			{
				case branch:
				{
					nodes[insertCounter].weight = 1;//1node weight & no edge.//perfect branch prediction
					break;
				}
				case load:
				{
					nodes[insertCounter].weight = 6;// 1+5
					break;
				}
			} 	    		    	
		}
		// 2B: all node weight is FU execution time,  branch =1 & load = based on simulation
		if(graphModel == GraphModel.base_RISC_CacheModel_NP || graphModel == GraphModel.base_RISC_CacheModel_PBP ||	
		graphModel == GraphModel.base_RISC_MemModel_CacheModel_NP || graphModel == GraphModel.base_RISC_MemModel_CacheModel_PBP)
		{
			switch(op)
			{
				case branch:
				{
					nodes[insertCounter].weight = 1;//perfect branch prediction
					break;
				}
				case load:
				{
					nodes[insertCounter].weight = (int)((nodes[insertCounter].robEntry.executionCompleteTime - nodes[insertCounter].robEntry.issueTime)/coreStepSize);//load latency from the simulator
					break;
				}
			} 	    		    	
	    }
		// 2C: all node weight is FU execution time,  branch =based on simulation & load = 6 
		if(graphModel == GraphModel.base_RISC_RBP || graphModel == GraphModel.base_RISC_MemModel_RBP )
		{
			switch(op)
			{
				case branch:
				{
					nodes[insertCounter].weight = (int)((nodes[insertCounter].robEntry.executionCompleteTime - nodes[insertCounter].robEntry.issueTime)/coreStepSize);
					break;
				}
				case load:
				{
					nodes[insertCounter].weight = 6;
					break;
				}
			} 	    		    	
	    }
		// 2D: all node weight is FU execution time,  branch & load =based on simulation 
		if(graphModel == GraphModel.base_RISC_CacheModel_RBP || graphModel == GraphModel.base_RISC_MemModel_CacheModel_RBP )
		{
			switch(op)
			{
				case branch:
				{
					nodes[insertCounter].weight = (int)((nodes[insertCounter].robEntry.executionCompleteTime - nodes[insertCounter].robEntry.issueTime)/coreStepSize);
					break;
				}
				case load:
				{
					nodes[insertCounter].weight = (int)((nodes[insertCounter].robEntry.executionCompleteTime - nodes[insertCounter].robEntry.issueTime)/coreStepSize);//load latency from the simulator
					break;
				}
			} 	    		    	
	    }
		
		//class 3: node weight involves operand available time with load and branch exceptions
		
		//3A: all nodes weight = operand available time including load & branch
				if(graphModel == GraphModel.FU_NP || graphModel == GraphModel.FU_PBP ||
						graphModel == GraphModel.FU_MemModel_NP ||graphModel == GraphModel.FU_MemModel_PBP )
				{
					nodes[insertCounter].weight = (int)((nodes[insertCounter].robEntry.executionCompleteTime - nodes[insertCounter].robEntry.operandAvailableTime)/coreStepSize);
				}
				
		//3B: all nodes weight = operand available time including branch & load weight based on simulation
				if(graphModel == GraphModel.FU_CacheModel_NP || graphModel == GraphModel.FU_CacheModel_PBP ||
						graphModel == GraphModel.FU_MemModel_CacheModel_NP ||graphModel == GraphModel.FU_MemModel_CacheModel_PBP)
				{
					if(op == OperationType.load )
					{
						nodes[insertCounter].weight = (int)((nodes[insertCounter].robEntry.executionCompleteTime - nodes[insertCounter].robEntry.issueTime)/coreStepSize);
					}
					else
					{
						nodes[insertCounter].weight = (int)((nodes[insertCounter].robEntry.executionCompleteTime - nodes[insertCounter].robEntry.operandAvailableTime)/coreStepSize);
					}
				}
				
		//3C: all nodes weight operand available time including load & branch weight based on simulation
				if(graphModel == GraphModel.FU_RBP || graphModel == GraphModel.FU_MemModel_RBP)
				{
					if(op == OperationType.branch )
					{
						nodes[insertCounter].weight = (int)((nodes[insertCounter].robEntry.executionCompleteTime - nodes[insertCounter].robEntry.issueTime)/coreStepSize);
					}
					else
					{
						nodes[insertCounter].weight = (int)((nodes[insertCounter].robEntry.executionCompleteTime - nodes[insertCounter].robEntry.operandAvailableTime)/coreStepSize);
					}
				}		
		//3D: all nodes weight operand available time , load & branch weight based on simulation
				if(graphModel == GraphModel.FU_CacheModel_RBP || graphModel == GraphModel.FU_MemModel_CacheModel_RBP)
				{
					if(op == OperationType.branch ||op == OperationType.load  )
					{
						nodes[insertCounter].weight = (int)((nodes[insertCounter].robEntry.executionCompleteTime - nodes[insertCounter].robEntry.issueTime)/coreStepSize);
					}
					else
					{
						nodes[insertCounter].weight = (int)((nodes[insertCounter].robEntry.executionCompleteTime - nodes[insertCounter].robEntry.operandAvailableTime)/coreStepSize);
					}
				}
		
		
		// Fields case
		if(nodes[insertCounter].weight < 0)
			nodes[insertCounter].weight = 0;
		insertCounter++;
		
		if(graphModel == GraphModel.Fields)
		{
			nodes[insertCounter-1].weight = 0;
			
			nodes[insertCounter].robEntry.copy(newEntry);
			nodes[insertCounter].weight = 0;
			insertCounter++;
			
			nodes[insertCounter].robEntry.copy(newEntry);
			nodes[insertCounter].weight = 0;
			insertCounter++;
		}
	}
		
	public boolean isWindowFull()
	{
		return (insertCounter >= windowSize);
	}
	public boolean checkRegOperandTypeMatch(ReorderBufferEntry source, ReorderBufferEntry dest) 
	{
		Operand src1 = dest.getInstruction().getSourceOperand1();
		Operand src2 = dest.getInstruction().getSourceOperand2();
		Operand srcMem1;
		Operand srcMem2;
		Operand dst = source.getInstruction().getDestinationOperand();;
		OperandType dstOperandType = null;
		OperandType src1OperandType = null;
		OperandType src2OperandType = null;
		
		
		if(dst==null)
		{
			return false;
		}
		dstOperandType = source.getInstruction().getDestinationOperand().getOperandType();
		
		if(dstOperandType != OperandType.integerRegister && dstOperandType != OperandType.vectorRegister)
			return false;
		
		if(src1!=null)
		{
			src1OperandType = src1.getOperandType();
		}
		if(src2!=null)
		{
			src2OperandType = src2.getOperandType();
		}
		
		if(src1!=null && (src1.getOperandType() == OperandType.integerRegister || src1.getOperandType() == OperandType.vectorRegister))
		{
			if(dstOperandType == src1OperandType)
			{
				if(source.getPhysicalDestinationRegister() == dest.getOperand1PhyReg1() || source.getPhysicalDestinationRegister() == dest.getOperand1PhyReg2())
				return true;
			}
		}
		if(src1!=null &&(src1.getOperandType()==OperandType.memory))
		{
			srcMem1 = dest.getInstruction().getSourceOperand1().getMemoryLocationFirstOperand();
			if(srcMem1!=null && (dstOperandType == srcMem1.getOperandType()))
			{
				if(source.getPhysicalDestinationRegister() == dest.getOperand1PhyReg1() )
				return true;
			}
			srcMem2 = dest.getInstruction().getSourceOperand1().getMemoryLocationSecondOperand();
			if(srcMem2!=null && (dstOperandType == srcMem2.getOperandType()))
			{
				if(source.getPhysicalDestinationRegister() == dest.getOperand1PhyReg2())
				return true;
			}
		}
		
		if(src2!=null &&(src2.getOperandType() == OperandType.integerRegister || src2.getOperandType() == OperandType.vectorRegister))
		{
			if(dstOperandType == src2OperandType)
			{
				if(source.getPhysicalDestinationRegister() == dest.getOperand2PhyReg1() || source.getPhysicalDestinationRegister() == dest.getOperand2PhyReg2())
				return true;
			}
		}
		if(src2!=null &&(src2.getOperandType()==OperandType.memory))
		{
			srcMem1 = dest.getInstruction().getSourceOperand2().getMemoryLocationFirstOperand();
			if(srcMem1!=null && (dstOperandType ==srcMem1.getOperandType()))
			{
				if(source.getPhysicalDestinationRegister() == dest.getOperand2PhyReg1() )
				return true;
			}
			srcMem2 = dest.getInstruction().getSourceOperand2().getMemoryLocationSecondOperand();
			if(srcMem2!=null && (dstOperandType ==srcMem2.getOperandType()))
			{
				if(source.getPhysicalDestinationRegister() == dest.getOperand2PhyReg2())
				return true;
			}
		}
		return false;
	}
	
	public void computeEdges()
	{
		Boolean operandTypeMatch;
		switch(graphModel)
		{
			case Fields:
			{
				//D-D edges
				for(int i = 0; i < insertCounter - 3; i = i + 3)
				{
					if((i+3)%(3*decodeWidth) == 0)
					{
						edges[i][i+3] = 1;
					}
					else
					{
						edges[i][i+3] = 0;
					}
				}
				
				//C-D edges
				for(int i = 2; i < insertCounter - ROBSize*3 + 2; i = i + 3)
				{
					edges[i][i + ROBSize * 3 - 2] = 0;
				}
				
				//E-D edges
				for(int i = 1; i < insertCounter - 3; i = i + 3)
				{
					if(nodes[i].robEntry.isMispredictedBranch || nodes[i].robEntry.isMispredictedPredicate)
					{
						edges[i][i+2] = iCacheLatency;
					}
				}
				
				//D-E edges
				for(int i = 0; i < insertCounter; i = i + 3)
				{
					edges[i][i+1] = 1;
				}
				
				//E-E edges
				for(int i = 1; i < insertCounter; i = i + 3)
				{
					ReorderBufferEntry source = nodes[i].robEntry;
					
					if(source.getInstruction().getOperationType() == OperationType.branch
							|| source.getInstruction().getOperationType() == OperationType.jump)
					{
						continue;
					}
					
					for(int j = i + 3; j < insertCounter; j = j + 3)
					{
						ReorderBufferEntry dest = nodes[j].robEntry;
						
						if(source.getThreadID() == dest.getThreadID()
								&& (/* register dependency */
									(source.getPhysicalDestinationRegister() != -1 && checkRegOperandTypeMatch(source,dest))
									|| /* memory dependency */
									(source.getInstruction().getOperationType() == OperationType.store
										&& dest.getInstruction().getOperationType() == OperationType.load
										&& source.getInstruction().getSourceOperand1MemValue() == dest.getInstruction().getSourceOperand1MemValue())
									))
						{
							edges[i][j] = (int)((nodes[i].robEntry.executionCompleteTime - nodes[i].robEntry.issueTime)/coreStepSize) - 1;
							if(source.getInstruction().getOperationType() == OperationType.store
								&& dest.getInstruction().getOperationType() == OperationType.load
								&& source.getInstruction().getSourceOperand1MemValue() == dest.getInstruction().getSourceOperand1MemValue())
								edges[i][j] = 0;
							
						}
						
						if(source.getThreadID() == dest.getThreadID()
								&& (/* another instruction writing to same architectural register */
									(source.getInstruction().getDestinationOperand() != null && dest.getInstruction().getDestinationOperand() != null)
									&& (source.getInstruction().getDestinationOperand().isIntegerRegisterOperand() || source.getInstruction().getDestinationOperand().isFloatRegisterOperand())
									&& source.getInstruction().getDestinationOperand().getOperandType() == dest.getInstruction().getDestinationOperand().getOperandType()
										&& source.getInstruction().getDestinationOperand().getValue() == dest.getInstruction().getDestinationOperand().getValue()))
						{
							break;
						}
						
						if(source.getThreadID() == dest.getThreadID()
								&& (/* another instruction writing to the same memory address */
									(source.getInstruction().getOperationType() == OperationType.store
									&& dest.getInstruction().getOperationType() == OperationType.store
									&& source.getInstruction().getSourceOperand1MemValue() == dest.getInstruction().getSourceOperand1MemValue())))
						{
							break;
						}
					
					
					}
				}
				
				//E-C edges
				for(int i = 1; i < insertCounter; i = i + 3)
				{
					edges[i][i+1] = (int)((nodes[i].robEntry.executionCompleteTime - nodes[i].robEntry.issueTime)/coreStepSize);
				}
				
				//C-C edges
				for(int i = 2; i < insertCounter - 3; i = i + 3)
				{
					if((i+1)%(3*commitWidth) == 0)
					{
						edges[i][i+3] = 1;
					}
					else
					{
						edges[i][i+3] = 0;
					}
					
				}
				break;
			}
			
			case DDG_NP:
			case DDG_PBP:
			case DDG_RBP:
			case DDG_MemModel_NP:
			case DDG_MemModel_PBP:
			case DDG_MemModel_RBP:
			case DDG_CacheModel_NP:
			case DDG_CacheModel_PBP:
			case DDG_CacheModel_RBP:
			case DDG_MemModel_CacheModel_NP:
			case DDG_MemModel_CacheModel_PBP:
			case DDG_MemModel_CacheModel_RBP:
				
			case base_RISC_NP:
			case base_RISC_PBP:
			case base_RISC_RBP:
			case base_RISC_MemModel_NP:
			case base_RISC_MemModel_PBP:
			case base_RISC_MemModel_RBP:
			case base_RISC_CacheModel_NP:
			case base_RISC_CacheModel_PBP:
			case base_RISC_CacheModel_RBP:
			case base_RISC_MemModel_CacheModel_NP:
			case base_RISC_MemModel_CacheModel_PBP:
			case base_RISC_MemModel_CacheModel_RBP:
				
			case FU_NP:
			case FU_PBP:
			case FU_RBP:
			case FU_MemModel_NP:
			case FU_MemModel_PBP:
			case FU_MemModel_RBP:
			case FU_CacheModel_NP:
			case FU_CacheModel_PBP:
			case FU_CacheModel_RBP:
			case FU_MemModel_CacheModel_NP:
			case FU_MemModel_CacheModel_PBP:
			case FU_MemModel_CacheModel_RBP:
			{
				//data dependency
				for(int i = 0; i < insertCounter; i = i + 1)
				{
					ReorderBufferEntry source = nodes[i].robEntry;
					for(int j = i + 1; j < insertCounter; j = j + 1)
					{
						ReorderBufferEntry dest = nodes[j].robEntry;
						
						
						if(source.getThreadID() == dest.getThreadID()  
								&& (/* register dependency */
									(source.getPhysicalDestinationRegister() != -1 && checkRegOperandTypeMatch(source,dest))
									|| /* memory dependency */
									(source.getInstruction().getOperationType() == OperationType.store
										&& dest.getInstruction().getOperationType() == OperationType.load
										&& source.getInstruction().getSourceOperand1MemValue() == dest.getInstruction().getSourceOperand1MemValue())
									))
						{
							edges[i][j] = 0; //edge of zero weight						
							
						}
						
						if(source.getThreadID() == dest.getThreadID()
								&& (/* another instruction writing to same architectural register */
									(source.getInstruction().getDestinationOperand() != null && dest.getInstruction().getDestinationOperand() != null)
									&& (source.getInstruction().getDestinationOperand().isIntegerRegisterOperand() || source.getInstruction().getDestinationOperand().isFloatRegisterOperand())
									&& source.getInstruction().getDestinationOperand().getOperandType() == dest.getInstruction().getDestinationOperand().getOperandType()
										&& source.getInstruction().getDestinationOperand().getValue() == dest.getInstruction().getDestinationOperand().getValue()))
						{
							break;
						}
						
						if(source.getThreadID() == dest.getThreadID()
								&& (/* another instruction writing to the same memory address */
									(source.getInstruction().getOperationType() == OperationType.store
									&& dest.getInstruction().getOperationType() == OperationType.store
									&& source.getInstruction().getSourceOperand1MemValue() == dest.getInstruction().getSourceOperand1MemValue())))
						{
							break;
						}
						
					}
				}
				
				//control dependency
				//realistic branch predictor case. 3 cycles penalty in case of mis-prediction.
				if(graphModel == GraphModel.DDG_RBP || graphModel == GraphModel.DDG_MemModel_RBP || graphModel == GraphModel.DDG_CacheModel_RBP || graphModel == GraphModel.DDG_MemModel_CacheModel_RBP ||
						graphModel == GraphModel.base_RISC_RBP  || graphModel == GraphModel.base_RISC_MemModel_RBP ||graphModel == GraphModel.base_RISC_CacheModel_RBP ||graphModel == GraphModel.base_RISC_MemModel_CacheModel_RBP ||
						graphModel == GraphModel.FU_RBP ||	graphModel == GraphModel.FU_MemModel_RBP|| graphModel == GraphModel.FU_CacheModel_RBP ||graphModel == GraphModel.FU_MemModel_CacheModel_RBP	)
				{
					for(int i = 0; i < insertCounter-1; i++)
					{
						if(nodes[i].robEntry.isMispredictedBranch || nodes[i].robEntry.isMispredictedPredicate)
						{
							for(int j=i; j < insertCounter-1; j++)
							{
								edges[i][j+1] = 3;//as per Fields paper.
							}
						}
					}
				}
				//no predictor case. whenever a branch, 3 cycles taken.
				if(graphModel == GraphModel.DDG_NP || graphModel == GraphModel.DDG_MemModel_NP || graphModel == GraphModel.DDG_CacheModel_NP || graphModel == GraphModel.DDG_MemModel_CacheModel_NP ||
				graphModel == GraphModel.base_RISC_NP  || graphModel == GraphModel.base_RISC_MemModel_NP ||graphModel == GraphModel.base_RISC_CacheModel_NP ||graphModel == GraphModel.base_RISC_MemModel_CacheModel_NP ||
				graphModel == GraphModel.FU_NP || graphModel == GraphModel.FU_MemModel_NP ||	graphModel == GraphModel.FU_CacheModel_NP ||	graphModel == GraphModel.FU_MemModel_CacheModel_NP	)	
				{
					for(int i = 0; i < insertCounter-1; i++)
					{
						if(nodes[i].robEntry.getInstruction().getOperationType()==OperationType.branch || 
								nodes[i].robEntry.getInstruction().getOperationType()==OperationType.jump||
								nodes[i].robEntry.getInstruction().isPredicate())
						{
							for(int j=i; j < insertCounter-1; j++)
							{
								edges[i][j+1] = 3;//as per Fields paper.
							}
						}
					}
				}
								
				//total store order
				if( graphModel == GraphModel.DDG_MemModel_NP || graphModel == GraphModel.DDG_MemModel_PBP ||graphModel == GraphModel.DDG_MemModel_RBP ||
					graphModel == GraphModel.DDG_MemModel_CacheModel_NP ||graphModel == GraphModel.DDG_MemModel_CacheModel_PBP ||graphModel == GraphModel.DDG_MemModel_CacheModel_RBP ||	
					graphModel == GraphModel.base_RISC_MemModel_NP ||graphModel == GraphModel.base_RISC_MemModel_PBP ||graphModel == GraphModel.base_RISC_MemModel_RBP ||
					graphModel == GraphModel.base_RISC_MemModel_CacheModel_NP || graphModel == GraphModel.base_RISC_MemModel_CacheModel_PBP ||graphModel == GraphModel.base_RISC_MemModel_CacheModel_RBP ||
					graphModel == GraphModel.FU_MemModel_NP || graphModel == GraphModel.FU_MemModel_PBP ||	graphModel == GraphModel.FU_MemModel_RBP ||
					graphModel == GraphModel.FU_MemModel_CacheModel_NP || graphModel == GraphModel.FU_MemModel_CacheModel_PBP ||	graphModel == GraphModel.FU_MemModel_CacheModel_RBP
					)			
				{
					for(int i = 0; i < insertCounter; i++)
					{
						if(nodes[i].robEntry.getInstruction().getOperationType() == OperationType.store)
						{
							for(int j = i + 1; j < insertCounter; j++)
							{
								if(nodes[j].robEntry.getInstruction().getOperationType() == OperationType.store)
								{
									edges[i][j] = 0;
									break;
								}
							}
						}
					}
				}
				
				//store to an address must happen after an earlier load to the same address
				if( graphModel == GraphModel.DDG_MemModel_NP || graphModel == GraphModel.DDG_MemModel_PBP ||graphModel == GraphModel.DDG_MemModel_RBP ||
						graphModel == GraphModel.DDG_MemModel_CacheModel_NP ||graphModel == GraphModel.DDG_MemModel_CacheModel_PBP ||graphModel == GraphModel.DDG_MemModel_CacheModel_RBP ||	
						graphModel == GraphModel.base_RISC_MemModel_NP ||graphModel == GraphModel.base_RISC_MemModel_PBP ||graphModel == GraphModel.base_RISC_MemModel_RBP ||
						graphModel == GraphModel.base_RISC_MemModel_CacheModel_NP || graphModel == GraphModel.base_RISC_MemModel_CacheModel_PBP ||graphModel == GraphModel.base_RISC_MemModel_CacheModel_RBP ||
						graphModel == GraphModel.FU_MemModel_NP || graphModel == GraphModel.FU_MemModel_PBP ||	graphModel == GraphModel.FU_MemModel_RBP ||
						graphModel == GraphModel.FU_MemModel_CacheModel_NP || graphModel == GraphModel.FU_MemModel_CacheModel_PBP ||	graphModel == GraphModel.FU_MemModel_CacheModel_RBP
						)
				{
					for(int i = 0; i < insertCounter; i++)
					{
						if(nodes[i].robEntry.getInstruction().getOperationType() == OperationType.load)
						{
							for(int j = i + 1; j < insertCounter; j++)
							{
								if(nodes[j].robEntry.getInstruction().getOperationType() == OperationType.store
										&& nodes[i].robEntry.getInstruction().getSourceOperand1MemValue() == nodes[j].robEntry.getInstruction().getSourceOperand1MemValue())
								{
									edges[i][j] = 0;
								}
							}
						}
					}
				}
				break;
			}
		}
	}
	
	public void computeCriticality()
	{
		boolean isActuallyCritical = false;
		boolean isPredictedCritical = false;
		if(config.CoreConfig.graphModel==GraphModel.Fields ||
						config.CoreConfig.graphModel==GraphModel.DDG_NP||config.CoreConfig.graphModel==GraphModel.DDG_PBP ||config.CoreConfig.graphModel==GraphModel.DDG_RBP||
						config.CoreConfig.graphModel==GraphModel.DDG_MemModel_NP ||config.CoreConfig.graphModel==GraphModel.DDG_MemModel_PBP || config.CoreConfig.graphModel==GraphModel.DDG_MemModel_RBP ||
						config.CoreConfig.graphModel==GraphModel.DDG_CacheModel_NP ||config.CoreConfig.graphModel==GraphModel.DDG_CacheModel_PBP || config.CoreConfig.graphModel==GraphModel.DDG_CacheModel_RBP ||
						config.CoreConfig.graphModel==GraphModel.DDG_MemModel_CacheModel_NP ||config.CoreConfig.graphModel==GraphModel.DDG_MemModel_CacheModel_PBP ||config.CoreConfig.graphModel==GraphModel.DDG_MemModel_CacheModel_RBP ||
						config.CoreConfig.graphModel==GraphModel.base_RISC_NP || config.CoreConfig.graphModel==GraphModel.base_RISC_PBP || config.CoreConfig.graphModel==GraphModel.base_RISC_RBP ||
						config.CoreConfig.graphModel==GraphModel.base_RISC_MemModel_NP || config.CoreConfig.graphModel==GraphModel.base_RISC_MemModel_PBP || config.CoreConfig.graphModel==GraphModel.base_RISC_MemModel_RBP ||
						config.CoreConfig.graphModel==GraphModel.base_RISC_CacheModel_NP || config.CoreConfig.graphModel==GraphModel.base_RISC_CacheModel_PBP || config.CoreConfig.graphModel==GraphModel.base_RISC_CacheModel_RBP ||
						config.CoreConfig.graphModel==GraphModel.base_RISC_MemModel_CacheModel_NP || config.CoreConfig.graphModel==GraphModel.base_RISC_MemModel_CacheModel_PBP ||config.CoreConfig.graphModel==GraphModel.base_RISC_MemModel_CacheModel_RBP || 		
						config.CoreConfig.graphModel==GraphModel.FU_NP ||	config.CoreConfig.graphModel==GraphModel.FU_PBP ||config.CoreConfig.graphModel==GraphModel.FU_RBP ||	
						config.CoreConfig.graphModel==GraphModel.FU_MemModel_NP ||config.CoreConfig.graphModel==GraphModel.FU_MemModel_PBP ||config.CoreConfig.graphModel==GraphModel.FU_MemModel_RBP ||					
						config.CoreConfig.graphModel==GraphModel.FU_CacheModel_NP ||config.CoreConfig.graphModel==GraphModel.FU_CacheModel_PBP ||config.CoreConfig.graphModel==GraphModel.FU_CacheModel_RBP 	||				
						config.CoreConfig.graphModel==GraphModel.FU_MemModel_CacheModel_NP ||config.CoreConfig.graphModel==GraphModel.FU_MemModel_CacheModel_PBP ||config.CoreConfig.graphModel==GraphModel.FU_MemModel_CacheModel_RBP )
		{
		//for fields, path comprises of edge weights only
		//for proposed ones, path comprises of both node and edge weights
		
		int ASAPGraphRuntime = -1;
		for(int i = 0; i < windowSize; i++)
		{
			computeASAPSchedule(i);
			if(nodes[i].ASAPSchedule + nodes[i].weight > ASAPGraphRuntime)
				ASAPGraphRuntime = nodes[i].ASAPSchedule + nodes[i].weight;
		}
		
		for(int i = windowSize - 1; i >= 0; i--)
		{
			computeGlobalALAPSchedule(i, ASAPGraphRuntime);
		}
		
		for(int i = windowSize - 1; i >= 0; i--)
		{
			computeLocalALAPSchedule(i, ASAPGraphRuntime);
		}
		
		for(int i = 0; i < windowSize; i = i + 1)
		{
			nodes[i].globalSlack = nodes[i].globalALAPSchedule - nodes[i].ASAPSchedule;
			nodes[i].localSlack = nodes[i].localALAPSchedule - nodes[i].ASAPSchedule;
		}
		
		computeApportionedSlack();
		IncomingPathLoadTable.clear();
		OutgoingPathLoadTable.clear();
		VisitedDescendants.clear();
		VisitedAncestors.clear();
		
		
		for(int i = startIndex; i < endIndex; i = i + increment)
		{	
			if(containingCore.getCoreConfig().criticalityDump || containingCore.getCoreConfig().DispersionIndex)
			{
				if(slackCountsForDump.containsKey(nodes[i].robEntry.getInstruction().getCISCProgramCounter()) == false)
				{
					SlackCounters newCounter = new SlackCounters();
					slackCountsForDump.put(nodes[i].robEntry.getInstruction().getCISCProgramCounter(), newCounter);
					newCounter.operation = nodes[i].robEntry.getInstruction().getOperationType().toString();
				}
				
				SlackCounters counter = slackCountsForDump.get(nodes[i].robEntry.getInstruction().getCISCProgramCounter());
				counter.numDynamicInstances++;
				if(nodes[i].globalSlack < SlackCounters.counterSize)
					{
					counter.globalSlackCounts[nodes[i].globalSlack]++;
					}
				else
					counter.globalSlackCounts[SlackCounters.counterSize-1]++;
				
				if(nodes[i].localSlack < SlackCounters.counterSize)
					counter.localSlackCounts[nodes[i].localSlack]++;
				else
					counter.localSlackCounts[SlackCounters.counterSize-1]++;
				
				if(nodes[i].apportionedSlack==-1)
					nodes[i].apportionedSlack = 0; 
				if(nodes[i].apportionedSlack < SlackCounters.counterSize)
					counter.apportionedSlackCounts[nodes[i].apportionedSlack]++;
				else
					counter.apportionedSlackCounts[SlackCounters.counterSize-1]++;
			}
		}
		
		for(int i = startIndex; i < endIndex; i = i + increment)
		{
			 
			if(nodes[i].robEntry.getInstruction().getOperationType() == OperationType.load)
			{
				long memadd= nodes[i].robEntry.getInstruction().getSourceOperand1MemValue();
				long cacheadd=containingCore.getExecEngine().getCoreMemorySystem().getL1Cache().getLineAddress(memadd);
				if(containingCore.getCoreConfig().LogPerLoadSummaries)				 
				{
					//System.out.println("foundIN"+"\t"+ foundIn +"\t"+ nodes[i].robEntry.getInstruction().getSerialNo());
					try {
						
						loadDetailsLogger.write((String.valueOf(nodes[i].robEntry.getInstruction().getSerialNo()))+ ",");
						loadDetailsLogger.write((String.valueOf(nodes[i].robEntry.getInstruction().getOperationType()))+",");
						loadDetailsLogger.write(String.format("0x%016X", (int)(nodes[i].robEntry.getInstruction().getCISCProgramCounter())) + ",");
						loadDetailsLogger.write(String.format("0x%016X", (int)(memadd))+ ",");
						loadDetailsLogger.write(String.format("0x%016X", (int)(cacheadd))+ ",");
						loadDetailsLogger.write(String.valueOf(nodes[i].globalSlack) + ",");
						loadDetailsLogger.write(String.valueOf(nodes[i].robEntry.cacheLevelAtWhichLoadHit)+ ",");
						loadDetailsLogger.write(String.valueOf(nodes[i].robEntry.issueTime) + ",");
						loadDetailsLogger.write(String.valueOf(nodes[i].robEntry.executionCompleteTime) + ",");
						loadDetailsLogger.write(String.valueOf(nodes[i].robEntry.operandAvailableTime) + ",");
						loadDetailsLogger.write("\n");
					} catch (IOException e) {
						e.printStackTrace();
					}
				}
			}
		}
			
		for(int i = startIndex; i < endIndex; i = i + increment)
		{
			 
			if(nodes[i].robEntry.getInstruction().getOperationType() == OperationType.load)
			{
				numLoads_total++;
				
//boolean isActuallyCritical = ((OutOrderExecutionEngine) containingCore.getExecEngine()).criticalitySubsystem.isCritical(nodes[i].globalSlack);
				
				isActuallyCritical = (containingCore.getCoreConfig().apportioningStrategy == ApportioningStrategy.None && ((OutOrderExecutionEngine) containingCore
						.getExecEngine()).criticalitySubsystem.isCritical(nodes[i].globalSlack))
						||(containingCore.getCoreConfig().apportioningStrategy == ApportioningStrategy.OracleExperiment && nodes[i].delayInduced == false);
				
				if(ArchitecturalComponent.getCore(0).getCoreConfig().predictorTableIndex == "LineAddress")
					isPredictedCritical = ((OutOrderExecutionEngine)containingCore.getExecEngine()).criticalitySubsystem.datalinePredictorTable.predict(containingCore.getExecEngine().getCoreMemorySystem().getL1Cache().getLineAddress(nodes[i].robEntry.getInstruction().getSourceOperand1MemValue()))==1?true:false;
				else
					isPredictedCritical = ((OutOrderExecutionEngine)containingCore.getExecEngine()).criticalitySubsystem.pcPredictorTable.predict(nodes[i].robEntry.getInstruction().getCISCProgramCounter())==1?true:false;//((OutOrderExecutionEngine)containingCore.getExecEngine()).criticalitySubsystem.isCritical(((OutOrderExecutionEngine)containingCore.getExecEngine()).criticalitySubsystem.predictGlobalSlack(nodes[i].robEntry.getInstruction().getCISCProgramCounter()));
				
				
				if(isActuallyCritical) {
					numCriticalLoads_total++;
				}					
				
				if(isActuallyCritical)
				{
					if(isPredictedCritical)
						numCriticalLoadsPredictedCorrectly_total++;
					else
						numCriticalLoadsPredictedIncorrectly_total++;
				}
				else
				{
					if(isPredictedCritical)
						numNonCriticalLoadsPredictedIncorrectly_total++;
					else
						numNonCriticalLoadsPredictedCorrectly_total++;
				}
				
				if(nodes[i].robEntry.receivedValueThroughLSQForward == false)
				{
					numLoads_wentToCache++;
					
					if(isActuallyCritical)
						numCriticalLoads_wentToCache++;
					
					if(isActuallyCritical)
					{
						if(isPredictedCritical)
							numCriticalLoadsPredictedCorrectly_wentToCache++;
						else
							numCriticalLoadsPredictedIncorrectly_wentToCache++;
					}
					else
					{
						if(isPredictedCritical)
							numNonCriticalLoadsPredictedIncorrectly_wentToCache++;
						else
							numNonCriticalLoadsPredictedCorrectly_wentToCache++;
					}
				}
			}
			
			if(nodes[i].globalSlack == 0)
			{
				numberOfCriticalENodes++;
			}
			
			if(graphModel == GraphModel.Fields
					&& (nodes[i-1].globalSlack == 0 || nodes[i].globalSlack == 0 || nodes[i+1].globalSlack == 0))
			{
				numberOfCriticalNodes++;
			}
			
			if(containingCore.getCoreConfig().criticalityBitVector)
			{
				try {
					if(nodes[i].globalSlack == 0)
					{
						ENodeSlack0File.write("1");
					}
					else
					{
						ENodeSlack0File.write("0");
					}
					
					if(graphModel == GraphModel.Fields
							&& (nodes[i-1].globalSlack == 0 || nodes[i].globalSlack == 0 || nodes[i+1].globalSlack == 0))
					{
						AnyNodeSlack0File.write("1");
					}
					else
					{
						AnyNodeSlack0File.write("0");
					}
				
					int dataAccessHeirarchyLatency = (int)((containingCore.getExecEngine().getCoreMemorySystem().getL1Cache().getLatency()
							+ containingCore.getExecEngine().getCoreMemorySystem().getL1Cache().getNextLevelCache(0).getLatency())/containingCore.getStepSize());
					if(nodes[i].globalSlack <= dataAccessHeirarchyLatency)
					{
						ENodeSlackL2File.write("1");
					}
					else
					{
						ENodeSlackL2File.write("0");
					}
					
					if(graphModel == GraphModel.Fields
							&& (nodes[i-1].globalSlack <= dataAccessHeirarchyLatency || nodes[i].globalSlack <= dataAccessHeirarchyLatency || nodes[i+1].globalSlack <= dataAccessHeirarchyLatency))
					{
						AnyNodeSlackL2File.write("1");
					}
					else
					{
						AnyNodeSlackL2File.write("0");
					}
				}
				catch(IOException e) {
					System.err.println("criticality bit vector: write error");
				}				
			}
			
			// frequency counts of each edge type
			if(graphModel == GraphModel.Fields)
			{
				int index = 0;
				
				int DNode = i-1;
				int lastArrivingEdgeNode = -1;
				int lastArrivingEdgeTime = -1;
				for(int j = 0; j < DNode; j++)
				{
					if(edges[j][DNode] != -1)
					{
						if(nodes[j].ASAPSchedule + edges[j][DNode] > lastArrivingEdgeTime)
						{
							lastArrivingEdgeTime = nodes[j].ASAPSchedule + edges[j][DNode];
							lastArrivingEdgeNode = j;
						}
						/*else if(nodes[j].ASAPSchedule + edges[j][DNode] == lastArrivingEdgeTime
								&& j == DNode - ROBSize*3 + 2)
						{
							lastArrivingEdgeTime = nodes[j].ASAPSchedule + edges[j][DNode];
							lastArrivingEdgeNode = j;
						}*/
					}
				}
				if(edges[DNode-3][DNode] != -1
						&& lastArrivingEdgeTime == nodes[DNode-3].ASAPSchedule + edges[DNode-3][DNode])
				{
					numberOfDDLastArrivingNodes++;
					if(nodes[DNode].globalSlack == 0/* || nodes[DNode+1].globalSlack == 0 || nodes[DNode+2].globalSlack == 0*/)
					{
						numberOfDDCriticalNodes++;
						index += 1;
					}
				}
				if(edges[DNode-2][DNode] != -1
						&& lastArrivingEdgeTime == nodes[DNode-2].ASAPSchedule + edges[DNode-2][DNode])
				{
					numberOfEDLastArrivingNodes++;
					if(nodes[DNode].globalSlack == 0/* || nodes[DNode+1].globalSlack == 0 || nodes[DNode+2].globalSlack == 0*/)
					{
						numberOfEDCriticalNodes++;
						index += 2;
					}
				}
				if(edges[DNode-ROBSize*3+2][DNode] != -1
						&& lastArrivingEdgeTime == nodes[DNode-ROBSize*3+2].ASAPSchedule + edges[DNode-ROBSize*3+2][DNode])
				{
					numberOfCDLastArrivingNodes++;
					if(nodes[DNode].globalSlack == 0/* || nodes[DNode+1].globalSlack == 0 || nodes[DNode+2].globalSlack == 0*/)
					{
						numberOfCDCriticalNodes++;
						index += 4;
					}
				}
				
				int ENode = i;
				lastArrivingEdgeNode = -1;
				lastArrivingEdgeTime = -1;
				for(int j = 0; j < ENode; j++)
				{
					if(edges[j][ENode] != -1)
					{
						if(nodes[j].ASAPSchedule + edges[j][ENode] > lastArrivingEdgeTime)
						{
							lastArrivingEdgeTime = nodes[j].ASAPSchedule + edges[j][ENode];
							lastArrivingEdgeNode = j;
						}
						else if(nodes[j].ASAPSchedule + edges[j][ENode] == lastArrivingEdgeTime
								&& j == ENode - 3)
						{
							lastArrivingEdgeTime = nodes[j].ASAPSchedule + edges[j][ENode];
							lastArrivingEdgeNode = j;
						}
					}
				}
				if(lastArrivingEdgeNode%3 == 1)
				{
					numberOfEELastArrivingNodes++;
					if(/*nodes[ENode-1].globalSlack == 0 || */nodes[ENode].globalSlack == 0/* || nodes[ENode+1].globalSlack == 0*/)
					{
						numberOfEECriticalNodes++;
						index += 8;
					}
				}
				
				int CNode = i+1;
				lastArrivingEdgeNode = -1;
				lastArrivingEdgeTime = -1;
				for(int j = 0; j < CNode; j++)
				{
					if(edges[j][CNode] != -1)
					{
						if(nodes[j].ASAPSchedule + edges[j][CNode] > lastArrivingEdgeTime)
						{
							lastArrivingEdgeTime = nodes[j].ASAPSchedule + edges[j][CNode];
							lastArrivingEdgeNode = j;
						}
						else if(nodes[j].ASAPSchedule + edges[j][CNode] == lastArrivingEdgeTime
								&& j == CNode - 3)
						{
							lastArrivingEdgeTime = nodes[j].ASAPSchedule + edges[j][CNode];
							lastArrivingEdgeNode = j;
						}
					}
				}
				if(lastArrivingEdgeNode == CNode - 3)
				{
					numberOfCCLastArrivingNodes++;
					if(/*nodes[CNode-2].globalSlack == 0 || nodes[CNode-1].globalSlack == 0 || */nodes[CNode].globalSlack == 0)
					{
						numberOfCCCriticalNodes++;
						index += 16;
					}
				}
				
//				if(nodes[i-1].globalSlack == 0 || nodes[i].globalSlack == 0 || nodes[i+1].globalSlack == 0)
//					edgewiseCriticalCounts[index]++;
			}
		}
		
		//some sanity checks
		
		if(graphModel != GraphModel.Fields) //TODO sanity check 1 case happens often in fields. assumed as sane. needs more thought!
		{
			
			
			for(int i = startIndex; i < windowSize-1; i = i + increment)
			{
				
				if(nodes[i].robEntry.getInstruction().getOperationType() == OperationType.loadAGU
						&& nodes[i].globalSlack < nodes[i+increment].globalSlack)
				{
					System.out.println("sanity check 1");
					//graphSnapshot();
					
				}
				
			}
		}
		
		for(int i = startIndex; i < windowSize-1; i = i + increment)
		{
			if(nodes[i].globalSlack < nodes[i].localSlack)
			{
				System.out.println("sanity check 2");
				//graphSnapshot();
			}
		}
		}
		if(graphModel == GraphModel.Simanthika_directConsumers ) 
		{
		for(int i = startIndex; i < endIndex; i = i + increment)
		{
			 
			if(nodes[i].robEntry.getInstruction().getOperationType() == OperationType.load)
			{
					numLoads_total++;			
					long Snum = nodes[i].robEntry.getInstruction().getSerialNo();				 
					isActuallyCritical = RenameLogic.LoadCheck(Snum, false, true);
					isPredictedCritical = ((OutOrderExecutionEngine)containingCore.getExecEngine()).criticalitySubsystem.pcPredictorTable.predict(nodes[i].robEntry.getInstruction().getCISCProgramCounter())==1?true:false;
					
				
				if(isActuallyCritical) {
					numCriticalLoads_total++;
				}					
				
				if(isActuallyCritical)
				{
					if(isPredictedCritical)
						numCriticalLoadsPredictedCorrectly_total++;
					else
						numCriticalLoadsPredictedIncorrectly_total++;
				}
				else
				{
					if(isPredictedCritical)
						numNonCriticalLoadsPredictedIncorrectly_total++;
					else
						numNonCriticalLoadsPredictedCorrectly_total++;
				}
				
				if(nodes[i].robEntry.receivedValueThroughLSQForward == false)
				{
					numLoads_wentToCache++;
					
					if(isActuallyCritical)
						numCriticalLoads_wentToCache++;
					
					if(isActuallyCritical)
					{
						if(isPredictedCritical)
							numCriticalLoadsPredictedCorrectly_wentToCache++;
						else
							numCriticalLoadsPredictedIncorrectly_wentToCache++;
					}
					else
					{
						if(isPredictedCritical)
							numNonCriticalLoadsPredictedIncorrectly_wentToCache++;
						else
							numNonCriticalLoadsPredictedCorrectly_wentToCache++;
					}
				}
			}
		}
		}
		if(graphModel == GraphModel.Eric_ALOLD || graphModel == GraphModel.Eric_QOLD) 
		{
		for(int i = startIndex; i < endIndex; i = i + increment)
		{
			 
			if(nodes[i].robEntry.getInstruction().getOperationType() == OperationType.load)
			{
					numLoads_total++;			
					int CPbitState = nodes[i].robEntry.getCPbit();	
					if(CPbitState ==1)
						isActuallyCritical = true;
					
					isPredictedCritical = ((OutOrderExecutionEngine)containingCore.getExecEngine()).criticalitySubsystem.pcPredictorTable.predict(nodes[i].robEntry.getInstruction().getCISCProgramCounter())==1?true:false;
					
				
				if(isActuallyCritical) {
					numCriticalLoads_total++;
				}					
				
				if(isActuallyCritical)
				{
					if(isPredictedCritical)
						numCriticalLoadsPredictedCorrectly_total++;
					else
						numCriticalLoadsPredictedIncorrectly_total++;
				}
				else
				{
					if(isPredictedCritical)
						numNonCriticalLoadsPredictedIncorrectly_total++;
					else
						numNonCriticalLoadsPredictedCorrectly_total++;
				}
				
				if(nodes[i].robEntry.receivedValueThroughLSQForward == false)
				{
					numLoads_wentToCache++;
					
					if(isActuallyCritical)
						numCriticalLoads_wentToCache++;
					
					if(isActuallyCritical)
					{
						if(isPredictedCritical)
							numCriticalLoadsPredictedCorrectly_wentToCache++;
						else
							numCriticalLoadsPredictedIncorrectly_wentToCache++;
					}
					else
					{
						if(isPredictedCritical)
							numNonCriticalLoadsPredictedIncorrectly_wentToCache++;
						else
							numNonCriticalLoadsPredictedCorrectly_wentToCache++;
					}
				}
			}
		}
		}
//		//graphsnapshot for specific serial numbers
//		for(int i = startIndex; i < endIndex; i = i + increment)
//		{
//			if(nodes[i].robEntry.getInstruction().getSerialNo()>500 && nodes[i].robEntry.getInstruction().getSerialNo()<=1100)
//				graphSnapshot();
//			
//		}
	}
	
	void computeASAPSchedule(int nodeIndex)
	{
		if(nodes[nodeIndex].ASAPSchedule > -1)
			return;
		
		for(int i = 0; i < nodeIndex; i++)
		{
			if(edges[i][nodeIndex] != -1)
			{
				if(nodes[i].ASAPSchedule == -1)
				{//don't see the code ever coming here
					System.out.println("should we be here?");
					computeASAPSchedule(i);
				}
				
				if(graphModel == GraphModel.Fields)
				{
					if(nodes[i].ASAPSchedule + edges[i][nodeIndex] > nodes[nodeIndex].ASAPSchedule)
					{
						nodes[nodeIndex].ASAPSchedule = nodes[i].ASAPSchedule + edges[i][nodeIndex];
					}
				}
				else
				{
					if(nodes[i].ASAPSchedule + nodes[i].weight + edges[i][nodeIndex] > nodes[nodeIndex].ASAPSchedule)
					{
						nodes[nodeIndex].ASAPSchedule = nodes[i].ASAPSchedule + nodes[i].weight + edges[i][nodeIndex]; 
					}
				}				
			}
		}
		
		if(nodes[nodeIndex].ASAPSchedule == -1)
			nodes[nodeIndex].ASAPSchedule = 0;
	}
	
	void computeGlobalALAPSchedule(int nodeIndex, int ASAPGraphRuntime)
	{
		if(nodes[nodeIndex].globalALAPSchedule < Integer.MAX_VALUE)
			return;
		
		for(int i = windowSize - 1; i > nodeIndex; i--)
		{
			if(edges[nodeIndex][i] != -1)
			{
				if(nodes[i].globalALAPSchedule == Integer.MAX_VALUE)
				{//don't see the code ever coming here
					System.out.println("should we be here?");
					computeGlobalALAPSchedule(i, ASAPGraphRuntime);
				}
				
				if(graphModel == GraphModel.Fields)
				{
					if(nodes[i].globalALAPSchedule - edges[nodeIndex][i] < nodes[nodeIndex].globalALAPSchedule)
					{
						nodes[nodeIndex].globalALAPSchedule = nodes[i].globalALAPSchedule - edges[nodeIndex][i]; 
					}
				}
				else
				{
					if(nodes[i].globalALAPSchedule - nodes[nodeIndex].weight - edges[nodeIndex][i] < nodes[nodeIndex].globalALAPSchedule)
					{
						nodes[nodeIndex].globalALAPSchedule = nodes[i].globalALAPSchedule - nodes[nodeIndex].weight - edges[nodeIndex][i]; 
					}
				}
			}
		}
		
		if(nodes[nodeIndex].globalALAPSchedule == Integer.MAX_VALUE)
		{
			if(graphModel == GraphModel.Fields)
				nodes[nodeIndex].globalALAPSchedule = ASAPGraphRuntime;
			else
				nodes[nodeIndex].globalALAPSchedule = ASAPGraphRuntime - nodes[nodeIndex].weight;
		}
	}
	
	void computeLocalALAPSchedule(int nodeIndex, int ASAPGraphRuntime)
	{
		if(nodes[nodeIndex].localALAPSchedule < Integer.MAX_VALUE)
			return;
		
		for(int i = windowSize - 1; i > nodeIndex; i--)
		{
			if(edges[nodeIndex][i] != -1)
			{
				if(graphModel == GraphModel.Fields)
				{
					if(nodes[i].ASAPSchedule - edges[nodeIndex][i] < nodes[nodeIndex].localALAPSchedule)
					{
						nodes[nodeIndex].localALAPSchedule = nodes[i].ASAPSchedule - edges[nodeIndex][i]; 
					}
				}
				else
				{
					if(nodes[i].ASAPSchedule - nodes[nodeIndex].weight - edges[nodeIndex][i] < nodes[nodeIndex].localALAPSchedule)
					{
						nodes[nodeIndex].localALAPSchedule = nodes[i].ASAPSchedule - nodes[nodeIndex].weight - edges[nodeIndex][i]; 
					}
				}
			}
		}
		
		if(nodes[nodeIndex].localALAPSchedule == Integer.MAX_VALUE)
		{
			if(graphModel == GraphModel.Fields)
				nodes[nodeIndex].localALAPSchedule = ASAPGraphRuntime;
			else
				nodes[nodeIndex].localALAPSchedule = ASAPGraphRuntime - nodes[nodeIndex].weight;
		}
	}
	
	int concernedCacheLatency;
	void computeApportionedSlack()
	{
		//looking at memory oriented optimizations
		
		switch(containingCore.getCoreConfig().apportioningStrategy)
		{
		case None:
		{
			for(int i = 0; i < windowSize; i++)
				nodes[i].apportionedSlack = 0;
			break;
		}
		
		case FixedConstantSlack :
		{
			int dataAccessHeirarchyLatency = (int)((containingCore.getExecEngine().getCoreMemorySystem().getL1Cache().getLatency()
					+ containingCore.getExecEngine().getCoreMemorySystem().getL1Cache().getNextLevelCache(0).getLatency())/containingCore.getStepSize());
			
			int startIndex = 0, increment = 1;
			if(graphModel == GraphModel.Fields)
			{
				startIndex = 1;
				increment = 3;
			}
			
			for(int i = startIndex; i < windowSize; i = i + increment)
			{
				if(nodes[i].robEntry.getInstruction().getOperationType() == OperationType.load)
				{
					int slackApportionedInMaxSlackApportionedIncomingPath = slackApportionedInMaxSlackApportionedIncomingPath(i);
					if(nodes[i].globalSlack > dataAccessHeirarchyLatency + slackApportionedInMaxSlackApportionedIncomingPath)
					{
						nodes[i].apportionedSlack = dataAccessHeirarchyLatency;						
					}
					else
					{
						nodes[i].apportionedSlack = 0;
					}
				}
				else
				{
					nodes[i].apportionedSlack = 0;
				}
			}
			
			break;
		}
		
		case FixedEquallyApportioned:
		{
			
			int dataAccessHeirarchyLatency = (int)((containingCore.getExecEngine().getCoreMemorySystem().getL1Cache().getLatency()
					+ containingCore.getExecEngine().getCoreMemorySystem().getL1Cache().getNextLevelCache(0).getLatency())/containingCore.getStepSize());
			
			int startIndex = 0, increment = 1;
			if(graphModel == GraphModel.Fields)
			{
				startIndex = 1;
				increment = 3;
			}
			
			for(int i = startIndex; i < windowSize; i = i + increment)
			{
				if(nodes[i].robEntry.getInstruction().getOperationType() == OperationType.load
						&& nodes[i].globalSlack > dataAccessHeirarchyLatency)
				{
					int numLoadsInMaxLoadPath = numLoadsInMaxLoadOutgoingPath(i) + numLoadsInMaxLoadIncomingPath(i);
					nodes[i].apportionedSlack = nodes[i].globalSlack / numLoadsInMaxLoadPath;
				}
				else
				{
					nodes[i].apportionedSlack = 0;
				}
			}
			
			break;
		}
		
		case Adaptive: /*TODO*/break;
		
		case OracleExperiment:
		{
			int startIndex = 0, increment = 1;
			if(graphModel == GraphModel.Fields)
			{
				startIndex = 1;
				increment = 3;
			}
			
			for(int i = startIndex; i < windowSize; i = i + increment)
			{
				//all loads that hit at the specific cache level and have enough slack to be forced to be a miss are candidates
				if(nodes[i].robEntry.getInstruction().getOperationType() == OperationType.load
						&& nodes[i].robEntry.cacheLevelAtWhichLoadHit == SystemConfig.cacheLevelAtWhichOracleExperimentIsDone
						&& nodes[i].globalSlack >= concernedCacheLatency)
				{
					nodes[i].sumAncestorsDescendants = numLoadsInMaxLoadOutgoingPath(i) + numLoadsInMaxLoadIncomingPath(i);//nodes[i] is counted in ancestor set as well as descendant set
					nodes[i].dynamicGlobalSlack = nodes[i].globalSlack;
					nodes[i].delayImpact = ((float)(nodes[i].sumAncestorsDescendants)/nodes[i].globalSlack);
					nodes[i].delayInduced = false;
					
				}
				else
				{
					nodes[i].dynamicGlobalSlack = 0;
				}
			}
			
			while(true)
			{
				//find load whose delay will cause the least impact
				int indexOfNodeToDelay = -1;
				for(int i = startIndex; i < windowSize; i = i + increment)
				{
					
					if(nodes[i].robEntry.getInstruction().getOperationType() == OperationType.load
							&& nodes[i].delayInduced == false
							&& nodes[i].robEntry.cacheLevelAtWhichLoadHit == SystemConfig.cacheLevelAtWhichOracleExperimentIsDone
							&& nodes[i].dynamicGlobalSlack >= concernedCacheLatency)
					{
						if(indexOfNodeToDelay == -1 || nodes[i].delayImpact < nodes[indexOfNodeToDelay].delayImpact)
							indexOfNodeToDelay = i;
					}
					
				}
				
				if(indexOfNodeToDelay == -1)
					break;
				
				//induce a delay in chosen load
				int originalDynamicGlobalSlack = nodes[indexOfNodeToDelay].dynamicGlobalSlack; 
				nodes[indexOfNodeToDelay].delayInduced = true;
				nodes[indexOfNodeToDelay].apportionedSlack = concernedCacheLatency;
				//reduce the apportioned slack in this load's ancestors and descendants
				reduceDynamicGlobalSlackAmongAncestors(indexOfNodeToDelay, originalDynamicGlobalSlack);
				reduceDynamicGlobalSlackAmongDescendants(indexOfNodeToDelay, originalDynamicGlobalSlack);
				VisitedDescendants.clear();
				VisitedAncestors.clear();
			}
			
			
			break;
		}
		}
	}
	
	int numLoadsInMaxLoadOutgoingPath(int nodeIndex)
	{
		if (OutgoingPathLoadTable.containsKey(nodeIndex)) {
			return OutgoingPathLoadTable.get(nodeIndex);
		}
		
		int numLoads = 0;
		
		int increment = 1;
		if(graphModel == GraphModel.Fields)
		{
			increment = 3;
		}
		
		for(int i = nodeIndex; i < windowSize; i = i + increment)
		{	
			if(edges[nodeIndex][i] > -1)
			{
				int numLoadsInThisChildsPath = numLoadsInMaxLoadOutgoingPath(i);
				if(numLoadsInThisChildsPath > numLoads)
					numLoads = numLoadsInThisChildsPath;
			}
		}
		
		if(nodes[nodeIndex].robEntry.getInstruction().getOperationType() == OperationType.load
				&& (SystemConfig.cacheLevelAtWhichOracleExperimentIsDone == -1
					|| (nodes[nodeIndex].robEntry.cacheLevelAtWhichLoadHit == SystemConfig.cacheLevelAtWhichOracleExperimentIsDone
							&& nodes[nodeIndex].globalSlack >= concernedCacheLatency)))
		{
			numLoads += 1;//including the load itself
		}
		
		nodes[nodeIndex].descendantLoads = numLoads;
		OutgoingPathLoadTable.put(nodeIndex, numLoads);
		
		return numLoads;
	}
	
	int numLoadsInMaxLoadIncomingPath(int nodeIndex)
	{
		if (IncomingPathLoadTable.containsKey(nodeIndex)) {
			return IncomingPathLoadTable.get(nodeIndex);
		}
		
		int numLoads = 0;
		
		int increment = 1;
		if(graphModel == GraphModel.Fields)
		{
			increment = 3;
		}
		
		for(int i = nodeIndex; i >= 0; i = i - increment)
		{	
			if(edges[i][nodeIndex] > -1)
			{
				int numLoadsInThisParentsPath = numLoadsInMaxLoadIncomingPath(i);
				if(numLoadsInThisParentsPath > numLoads)
					numLoads = numLoadsInThisParentsPath;
			}
		}
		
		if(nodes[nodeIndex].robEntry.getInstruction().getOperationType() == OperationType.load
				&& (SystemConfig.cacheLevelAtWhichOracleExperimentIsDone == -1
					|| (nodes[nodeIndex].robEntry.cacheLevelAtWhichLoadHit == SystemConfig.cacheLevelAtWhichOracleExperimentIsDone
						&& nodes[nodeIndex].globalSlack >= concernedCacheLatency)))
		{
			numLoads += 1;//including the load itself.
		}
		
		nodes[nodeIndex].ancestorLoads = numLoads;
		IncomingPathLoadTable.put(nodeIndex, numLoads);
		
		return numLoads;
	}
	
	void reduceDynamicGlobalSlackAmongDescendants(int nodeIndex, int dynamicGlobalSlackOfNodeBeingDelayed)
	{
		if (VisitedDescendants.containsKey(nodeIndex) && VisitedDescendants.get(nodeIndex)) {
	        return;
	    }
		int numLoads = 0;
		
		int increment = 1;
		if(graphModel == GraphModel.Fields)
		{
			increment = 3;
		}
		
		for(int i = nodeIndex; i < windowSize; i = i + increment)
		{	
			if(edges[nodeIndex][i] > -1)
			{
				reduceDynamicGlobalSlackAmongDescendants(i, dynamicGlobalSlackOfNodeBeingDelayed);
			}
		}
		
		if(nodes[nodeIndex].robEntry.getInstruction().getOperationType() == OperationType.load
				&& (SystemConfig.cacheLevelAtWhichOracleExperimentIsDone == -1
				|| (nodes[nodeIndex].robEntry.cacheLevelAtWhichLoadHit == SystemConfig.cacheLevelAtWhichOracleExperimentIsDone
					&& nodes[nodeIndex].globalSlack >= concernedCacheLatency))
				&& nodes[nodeIndex].delayInduced == false)
		{
			if(nodes[nodeIndex].dynamicGlobalSlack >= dynamicGlobalSlackOfNodeBeingDelayed)
				nodes[nodeIndex].dynamicGlobalSlack = ((nodes[nodeIndex].dynamicGlobalSlack > concernedCacheLatency) ? (nodes[nodeIndex].dynamicGlobalSlack - concernedCacheLatency) : (0));
			if(dynamicGlobalSlackOfNodeBeingDelayed > nodes[nodeIndex].dynamicGlobalSlack)
			{
				if(dynamicGlobalSlackOfNodeBeingDelayed - concernedCacheLatency < nodes[nodeIndex].dynamicGlobalSlack)
					nodes[nodeIndex].dynamicGlobalSlack = dynamicGlobalSlackOfNodeBeingDelayed - concernedCacheLatency; //nodes[nodeIndex].dynamicGlobalSlack need not get decremented by concernedCacheLatency (that is too large a decrement)
				//else nodes[nodeIndex].dynamicGlobalSlack remains unchanged
			}
			nodes[nodeIndex].delayImpact = ((float)(nodes[nodeIndex].sumAncestorsDescendants)/nodes[nodeIndex].dynamicGlobalSlack);
		}
		VisitedDescendants.put(nodeIndex,true);
	}
	
	void reduceDynamicGlobalSlackAmongAncestors(int nodeIndex, int dynamicGlobalSlackOfNodeBeingDelayed)
	{
		if (VisitedAncestors.containsKey(nodeIndex) && VisitedAncestors.get(nodeIndex)) {
	        return;
	    }
		int numLoads = 0;
		
		int increment = 1;
		if(graphModel == GraphModel.Fields)
		{
			increment = 3;
		}
		
		for(int i = nodeIndex; i >= 0; i = i - increment)		
		{	
			if(edges[i][nodeIndex] > -1)
			{
				reduceDynamicGlobalSlackAmongAncestors(i, dynamicGlobalSlackOfNodeBeingDelayed);
			}
		}
		
		if(nodes[nodeIndex].robEntry.getInstruction().getOperationType() == OperationType.load
				&& (SystemConfig.cacheLevelAtWhichOracleExperimentIsDone == -1
				|| (nodes[nodeIndex].robEntry.cacheLevelAtWhichLoadHit == SystemConfig.cacheLevelAtWhichOracleExperimentIsDone
					&& nodes[nodeIndex].globalSlack >= concernedCacheLatency))
				&& nodes[nodeIndex].delayInduced == false)
		{
			if(nodes[nodeIndex].dynamicGlobalSlack >= dynamicGlobalSlackOfNodeBeingDelayed)
				nodes[nodeIndex].dynamicGlobalSlack = ((nodes[nodeIndex].dynamicGlobalSlack > concernedCacheLatency) ? (nodes[nodeIndex].dynamicGlobalSlack - concernedCacheLatency) : (0));
			if(dynamicGlobalSlackOfNodeBeingDelayed > nodes[nodeIndex].dynamicGlobalSlack)
			{
				if(dynamicGlobalSlackOfNodeBeingDelayed - concernedCacheLatency < nodes[nodeIndex].dynamicGlobalSlack)
					nodes[nodeIndex].dynamicGlobalSlack = dynamicGlobalSlackOfNodeBeingDelayed - concernedCacheLatency; //nodes[nodeIndex].dynamicGlobalSlack need not get decremented by concernedCacheLatency (that is too large a decrement)
				//else nodes[nodeIndex].dynamicGlobalSlack remains unchanged
			}
			nodes[nodeIndex].delayImpact = ((float)(nodes[nodeIndex].sumAncestorsDescendants)/nodes[nodeIndex].dynamicGlobalSlack);
		}
		VisitedAncestors.put(nodeIndex,true);
	}
	
	int slackApportionedInMaxSlackApportionedIncomingPath(int nodeIndex)
	{
		int slackApportioned = 0;
		
		int increment = 1;
		if(graphModel == GraphModel.Fields)
		{
			increment = 3;
		}
		
		for(int i = nodeIndex; i >= 0; i = i - increment)
		{	
			if(edges[i][nodeIndex] > -1)
			{
				int slackApportionedInMaxSlackApportionedIncomingPath = slackApportionedInMaxSlackApportionedIncomingPath(i);
				if(slackApportionedInMaxSlackApportionedIncomingPath > slackApportioned)
					slackApportioned = slackApportionedInMaxSlackApportionedIncomingPath;
			}
		}
		
		if(nodes[nodeIndex].robEntry.getInstruction().getOperationType() == OperationType.load)
		{
			int dataAccessHeirarchyLatency = (int)((containingCore.getExecEngine().getCoreMemorySystem().getL1Cache().getLatency()
					+ containingCore.getExecEngine().getCoreMemorySystem().getL1Cache().getNextLevelCache(0).getLatency())/containingCore.getStepSize());
			slackApportioned += dataAccessHeirarchyLatency;
		}
		
		return slackApportioned;
	}
	
	public void criticalityDump()
	{
		StringBuilder dumpfilename = new StringBuilder();
		dumpfilename.append(SimulationConfig.outputFileName);
		dumpfilename.append("_criticalityDump.txt");
		
		try {
			FileWriter f = new FileWriter(dumpfilename.toString());
			Iterator<Entry<Long, SlackCounters>> it = slackCountsForDump.entrySet().iterator();
		    while (it.hasNext()) {
		        Map.Entry<Long, SlackCounters> pair = (Map.Entry<Long, SlackCounters>)it.next();		        
		        SlackCounters counters = pair.getValue();
		        f.write(String.format("0x%016X", (int)pair.getKey().intValue()));
		        f.write("\t");
		        f.write(counters.operation);
		        f.write("\t");
		        f.write(String.valueOf(counters.numDynamicInstances));
		        f.write("\t");
		        for(int i = 0; i < SlackCounters.counterSize; i++)
		        {
		        	f.write(String.valueOf(counters.globalSlackCounts[i]));
		        	f.write("\t");
		        }
		        for(int i = 0; i < SlackCounters.counterSize; i++)
		        {
		        	f.write(String.valueOf(counters.localSlackCounts[i]));
		        	f.write("\t");
		        }
		        for(int i = 0; i < SlackCounters.counterSize; i++)
		        {
		        	f.write(String.valueOf(counters.apportionedSlackCounts[i]));
		        	f.write("\t");
		        }
		        f.write("\n");
		        
		        it.remove(); // avoids a ConcurrentModificationException
		    }
		    f.close();
		} catch (IOException e) {
			System.err.println("criticality dump: file write error");
		}	
	}
	
	/*public void graphSnapshot()
	{
		StringBuilder graphfilename = new StringBuilder();
		graphfilename.append(SimulationConfig.outputFileName);
		graphfilename.append("_graph" + graphSnapShotCounter + ".gv");
		graphSnapShotCounter++;
		
		
		  int s = startIndex; 
		  if(graphModel == GraphModel.Fields) 
			  s = s - 1;
		 
		
		try {
			FileWriter f = new FileWriter(graphfilename.toString());
			
			f.write("digraph criticality_graph {\n");
			
			//for(int i = s; i < endIndex; i++)
			for(int i=0;i<windowSize;i++)
			{
				for(int j = s; j < endIndex; j++)
				//for(int j = 0; j < windowSize; j++)
				{
					if(edges[i][j] > -1)
					{
						f.write(String.valueOf(i));
						f.write(" -> ");
						f.write(String.valueOf(j));
						f.write(" [label=\"" + String.valueOf(edges[i][j]) + "\"");
						if(nodes[i].globalSlack == 0 && nodes[j].globalSlack == 0
								&& (nodes[i].ASAPSchedule + edges[i][j] == nodes[j].ASAPSchedule))
						{
							f.write(" ,style=bold, color=red");
						}
						f.write("];\n");
					}
				}
			}
			
			//for(int i = s; i < endIndex; i++)
			for(int i=0;i<windowSize;i++)
			{
				f.write(String.valueOf(i));
				f.write(" [label=\"");
				f.write(String.valueOf(nodes[i].robEntry.getInstruction().getSerialNo()));
				f.write(" ");
				f.write(String.format("0x%016X", (int)(nodes[i].robEntry.getInstruction().getCISCProgramCounter())));
				f.write(" ");
				f.write(nodes[i].robEntry.getInstruction().getOperationType().name());
				f.write(" ");
				if(graphModel == GraphModel.Fields && i%3 == 1)
					f.write(String.valueOf((int)((nodes[i].robEntry.executionCompleteTime - nodes[i].robEntry.issueTime)/coreStepSize)));
				else
					f.write(String.valueOf(nodes[i].weight));
				f.write(" ");
				//f.write(String.valueOf((int)((nodes[i].robEntry.executionCompleteTime))));
				//f.write(" ");
				//f.write(String.valueOf((int)((nodes[i].robEntry.issueTime))));
				//f.write(" ");
				//f.write(String.valueOf((int)((nodes[i].robEntry.operandAvailableTime))));
				//f.write(" ");
				//f.write(String.valueOf(nodes[i].ASAPSchedule));
				//f.write(" ");
				//f.write(String.valueOf(nodes[i].globalALAPSchedule));
				//f.write(" ");
//				f.write(String.valueOf(nodes[i].localALAPSchedule));
//				f.write(" ");
				f.write(String.valueOf(nodes[i].globalSlack));
				//f.write("\"");
				//f.write(String.valueOf(nodes[i].localSlack));
				f.write(" ");
				//f.write(String.valueOf(nodes[i].apportionedSlack));
				//f.write(" ");
				//f.write(String.valueOf(nodes[i].ancestorLoads));
				//f.write(" ");
				//f.write(String.valueOf(nodes[i].descendantLoads));
				//f.write(" ");
				f.write(String.valueOf(nodes[i].robEntry.cacheLevelAtWhichLoadHit));
				f.write("\"");
				if(nodes[i].globalSlack == 0)
					f.write(" shape=box ");
				if(i%3 == 0 && graphModel == GraphModel.Fields)
					f.write(" color=yellow");
				if(i%3 == 1 && graphModel == GraphModel.Fields)
					f.write(" color=green");
				if(nodes[i].robEntry.hitConvertedDueToOracleExperiment)
					f.write(", peripheries = 3");
				f.write("];\n");
			}
			
			f.write("}\n");
			
		    f.close();
		} catch (IOException e) {
			System.err.println("graph snapshot: file write error");
		}
		
		StringBuilder logfilename = new StringBuilder();
		logfilename.append(SimulationConfig.outputFileName);
		logfilename.append("_PerInstructionLog" + (graphSnapShotCounter-1) + ".log");
		
		try {
			FileWriter f = new FileWriter(logfilename.toString());
			
			long lastSerialNumberSeen = -1;
			long referenceStartTime = -1;
			s = (graphModel == GraphModel.Fields) ? 1 : 0;
			int inc = (graphModel == GraphModel.Fields) ? 3 : 1;
			for(int i = s; i < windowSize; i += inc)
			{
				ReorderBufferEntry robEntry = nodes[i].robEntry;
				Instruction ins = robEntry.getInstruction();
				if(ins.getSerialNo() != lastSerialNumberSeen)
				{
					if(referenceStartTime == -1)
						referenceStartTime = robEntry.decodeTime; 
					f.write(ins.getSerialNo()
								+ "," + Long.toHexString(ins.getCISCProgramCounter())
								+ "," + ins.getOperationType().name()
								+ "," + robEntry.getOperand1PhyReg1()
								+ "," + robEntry.getOperand1PhyReg2()
								+ "," + robEntry.getOperand2PhyReg1()
								+ "," + robEntry.getOperand2PhyReg2()
								+ "," + robEntry.getPhysicalDestinationRegister()
								+ "," + ins.getSourceOperand1MemValue()
								+ "," + ins.isMispredictedBranch
								+ "," + ins.isMispredictedPredicate
								+ "," + ((robEntry.decodeTime - referenceStartTime) / coreStepSize)
								+ "," + ((robEntry.operandAvailableTime - referenceStartTime) / coreStepSize)
								+ "," + ((robEntry.issueTime - referenceStartTime) / coreStepSize)
								+ "," + ((robEntry.issueToL1Time - referenceStartTime) / coreStepSize)
								+ "," + ((robEntry.executionCompleteTime - referenceStartTime) / coreStepSize)
								+ "," + ((robEntry.commitTime - referenceStartTime) / coreStepSize)
								+ "," + nodes[i].ASAPSchedule
								+ "," + nodes[i].globalALAPSchedule
								+ "," + nodes[i].globalSlack
								+ "," + robEntry.cacheLevelAtWhichLoadHit
								+ "," + robEntry.hitConvertedDueToOracleExperiment
								+ "\n"
								);
					lastSerialNumberSeen = ins.getSerialNo();
				}
			}
			
		    f.close();
		} catch (IOException e) {
			System.err.println("graph snapshot: file write error");
		}
	}*/
	public void graphSnapshot()
	{

		StringBuilder graphfilename = new StringBuilder();
		graphfilename.append(SimulationConfig.outputFileName);
		graphfilename.append("_graph" + graphSnapShotCounter + ".gv");
		graphSnapShotCounter++;

		int s = startIndex; 
		if(graphModel == GraphModel.Fields) 
			s = s - 1;

		try {
			FileWriter f = new FileWriter(graphfilename.toString());

			f.write("digraph criticality_graph {\n");

			// Writing edges only for execute nodes
			for(int i = 0; i < windowSize; i++)
			{
				if (i % 3 != 1) // consider execute nodes (dispatch=0, execute=1, commit=2)
					continue;

				for(int j = 0; j < windowSize; j++)
				{
					if (j % 3 != 1) // e-e edges
						continue;

					if(edges[i][j] > -1)
					{
						f.write(String.valueOf(nodes[i].robEntry.getInstruction().getSerialNo()));
						f.write(" -> ");
						f.write(String.valueOf(nodes[j].robEntry.getInstruction().getSerialNo()));
						f.write(" [label=\"" + String.valueOf(edges[i][j]) + "\"");
						if(nodes[i].globalSlack == 0 && nodes[j].globalSlack == 0
								&& (nodes[i].ASAPSchedule + edges[i][j] == nodes[j].ASAPSchedule))
						{
							f.write(" ,style=bold, color=red");
						}
						f.write("];\n");
					}
				}
				
//				// e-d edges
//				if((i+2) < windowSize && edges[i][i+2] > -1)
//				{
//					for(int j = i+3; j < windowSize; j = j + 3)
//					{
//						f.write(String.valueOf(nodes[i].robEntry.getInstruction().getSerialNo()));
//						f.write(" -> ");
//						f.write(String.valueOf(nodes[j].robEntry.getInstruction().getSerialNo()));
//						f.write(" [style=invis];\n");
//					}
//				}
			}

			// Writing execute nodes for load and branch
			for(int i = 0; i < windowSize; i++)
			{
				if (i % 3 != 1)
					continue;

				String operationType = nodes[i].robEntry.getInstruction().getOperationType().name();
				int cacheHitlevel = (nodes[i].robEntry.cacheLevelAtWhichLoadHit);
				Boolean misPred = nodes[i].robEntry.isMispredictedBranch || nodes[i].robEntry.isMispredictedPredicate;
//				// Filter out LoadAGU
//				if (operationType.equals("loadAGU"))
//					continue;

				f.write(String.valueOf(nodes[i].robEntry.getInstruction().getSerialNo()));
				f.write(" [");

				// Only print label for Load nodes
				if (operationType.equals("load"))
				{
					f.write("label=\"");
					//f.write(String.valueOf(i));
					// f.write(" ");
					f.write(String.valueOf(nodes[i].robEntry.getInstruction().getSerialNo()));
					f.write(" ");
					//f.write(String.format("0x%016X", (int)(nodes[i].robEntry.getInstruction().getCISCProgramCounter())));
					//f.write(" ");
					//f.write(nodes[i].robEntry.getInstruction().getOperationType().name());
					// f.write(" ");
					f.write(String.valueOf(nodes[i].globalSlack));
					f.write(" ");
					f.write(String.valueOf(nodes[i].robEntry.cacheLevelAtWhichLoadHit));
					f.write("\" ");
				}

				if (operationType.equals("branch") || operationType.equals("jump") || nodes[i].robEntry.getInstruction().isPredicate())
				{
					f.write("label=\"");
					//f.write(String.valueOf(i));
					//f.write(" ");
					f.write(String.valueOf(nodes[i].robEntry.getInstruction().getSerialNo()));
					f.write(" ");
					f.write(String.valueOf(misPred));
					f.write(" ");
					//f.write(String.format("0x%016X", (int)(nodes[i].robEntry.getInstruction().getCISCProgramCounter())));
					//f.write(" ");
					//f.write(nodes[i].robEntry.getInstruction().getOperationType().name());
					// f.write(" ");
					//f.write(String.valueOf(nodes[i].globalSlack));
					//f.write(" ");
					// f.write(String.valueOf(nodes[i].robEntry.cacheLevelAtWhichLoadHit));
					f.write("\" ");
				}
				// Critical path nodes are rectangles, others are circles
				if (nodes[i].globalSlack == 0)
					f.write("shape=rectangle ");
				else if (nodes[i].globalSlack >= 1 && nodes[i].globalSlack < 9)
					f.write("shape=diamond ");
				else
					f.write("shape=ellipse ");

				if ((operationType.equals("branch") || operationType.equals("jump") || nodes[i].robEntry.getInstruction().isPredicate()) && !misPred)
					f.write("style=filled, fillcolor=yellow,color=magenta ");
				else if ((operationType.equals("branch") || operationType.equals("jump") || nodes[i].robEntry.getInstruction().isPredicate()) && misPred)
					f.write("style=filled, fillcolor=orange,color=blue ");
				else if (operationType.equals("load") && cacheHitlevel==1 )
					f.write("style=filled, fillcolor=green ");
				else if (operationType.equals("load") && cacheHitlevel!=1 )
					f.write("style=filled, fillcolor=grey ");
				
				if(nodes[i].robEntry.hitConvertedDueToOracleExperiment)
					f.write(", peripheries = 3");

				f.write("];\n");
			}

			f.write("}\n");
			f.close();
		} catch (IOException e) {
			System.err.println("graph snapshot: file write error");
		}
		
		StringBuilder logfilename = new StringBuilder();
		logfilename.append(SimulationConfig.outputFileName);
		logfilename.append("_PerInstructionLog" + (graphSnapShotCounter-1) + ".log");
		
		try {
			FileWriter f = new FileWriter(logfilename.toString());
			
			long lastSerialNumberSeen = -1;
			long referenceStartTime = -1;
			s = (graphModel == GraphModel.Fields) ? 1 : 0;
			int inc = (graphModel == GraphModel.Fields) ? 3 : 1;
			for(int i = s; i < windowSize; i += inc)
			{
				ReorderBufferEntry robEntry = nodes[i].robEntry;
				Instruction ins = robEntry.getInstruction();
				if(ins.getSerialNo() != lastSerialNumberSeen)
				{
					if(referenceStartTime == -1)
						referenceStartTime = robEntry.decodeTime; 
					f.write(ins.getSerialNo()
								+ "," + Long.toHexString(ins.getCISCProgramCounter())
								+ "," + ins.getOperationType().name()
								+ "," + robEntry.getOperand1PhyReg1()
								+ "," + robEntry.getOperand1PhyReg2()
								+ "," + robEntry.getOperand2PhyReg1()
								+ "," + robEntry.getOperand2PhyReg2()
								+ "," + robEntry.getPhysicalDestinationRegister()
								+ "," + ins.getSourceOperand1MemValue()
								+ "," + ins.isMispredictedBranch
								+ "," + ins.isMispredictedPredicate
								+ "," + ((robEntry.decodeTime - referenceStartTime) / coreStepSize)
								+ "," + ((robEntry.operandAvailableTime - referenceStartTime) / coreStepSize)
								+ "," + ((robEntry.issueTime - referenceStartTime) / coreStepSize)
								+ "," + ((robEntry.issueToL1Time - referenceStartTime) / coreStepSize)
								+ "," + ((robEntry.executionCompleteTime - referenceStartTime) / coreStepSize)
								+ "," + ((robEntry.commitTime - referenceStartTime) / coreStepSize)
								+ "," + nodes[i].ASAPSchedule
								+ "," + nodes[i].globalALAPSchedule
								+ "," + nodes[i].globalSlack
								+ "," + robEntry.cacheLevelAtWhichLoadHit
								+ "," + robEntry.hitConvertedDueToOracleExperiment
								+ "\n"
								);
					lastSerialNumberSeen = ins.getSerialNo();
				}
			}
			
		    f.close();
		} catch (IOException e) {
			System.err.println("graph snapshot: file write error");
		}
	}


	public void dispersionIndex() {
		StringBuilder dumpfilename = new StringBuilder();
		dumpfilename.append(SimulationConfig.outputFileName);
		dumpfilename.append("_dispersionIndex.csv");
		double mean_pc = 0;
		double variance_pc = 0;
		double vmr_pc = 0;
		double weighted_vmr = 0;
		double weighted_sum_of_ratios = 0;
		double weighted_sum_of_pcDynamicInstances = 0;
		double dispersionIndex = 0;
		try {
			FileWriter f = new FileWriter(dumpfilename.toString());
			Iterator<Entry<Long, SlackCounters>> it = slackCountsForDump.entrySet().iterator();
		    while (it.hasNext()) {
		        Map.Entry<Long, SlackCounters> pair = (Map.Entry<Long, SlackCounters>)it.next();		        
		        SlackCounters counters = pair.getValue();
		        f.write(String.format("0x%016X", (int)pair.getKey().intValue()));
		        f.write("\t");
		        f.write(counters.operation);
		        f.write("\t");
		        pcDynamicInstances.add(counters.numDynamicInstances);
		        f.write(String.valueOf(counters.numDynamicInstances));
		        f.write("\t");
		        for(int i = 0; i < SlackCounters.counterSize; i++)
		        {
		        	//f.write(String.valueOf(counters.globalSlackCounts[i]));
		        	//f.write("\t");
		        	SlackCounts.add((long) counters.globalSlackCounts[i]);
		        }
		        
		        mean_pc = mean(SlackCounts,counters.numDynamicInstances, SlackCounts.size());
		        f.write(String.valueOf(mean_pc));
		        f.write("\t");
		        variance_pc = variance(SlackCounts,counters.numDynamicInstances, SlackCounts.size(),mean_pc);
		        f.write(String.valueOf(variance_pc));
		        f.write("\t");
		        if(mean_pc!=0)
		        	vmr_pc = variance_pc / mean_pc;
		        else
		        	vmr_pc = 0;
		        f.write(String.valueOf(vmr_pc));
		        f.write("\t");
		        weighted_vmr = vmr_pc * counters.numDynamicInstances;
		        weightedVMR.add(weighted_vmr);
		        f.write(String.valueOf(weighted_vmr));
		        f.write("\t");
		        f.write("\n");
				
		        it.remove(); // avoids a ConcurrentModificationException
		        SlackCounts.clear();  
		    }
		   
		    for(int j=0; j<weightedVMR.size();j++) 
		    {
		    	weighted_sum_of_ratios += weightedVMR.get(j);
		    	weighted_sum_of_pcDynamicInstances += pcDynamicInstances.get(j);
		    }
		    f.write("\n");
		    f.write("weighted_sum_of_pcDynamicInstances");
		    f.write(String.valueOf(weighted_sum_of_pcDynamicInstances));
		    f.write("\n");
		    f.write("sum of weighted VMRs");
		    f.write(String.valueOf(weighted_sum_of_ratios));
		    f.write("\n");
		    dispersionIndex = weighted_sum_of_ratios / weighted_sum_of_pcDynamicInstances;
		    f.write("dispersion index based on weighted pcDynamicInstances");
		    f.write(String.valueOf(dispersionIndex));
		    f.write("\n");
		    f.close();
		} catch (IOException e) {
			System.err.println("dispersion index dump: file write error");
		}		
}
	
	
	static double mean (ArrayList<Long> a,int d, int n)
	{
		// Compute mean (average of elements)
		long sum = 0;

		for (int i = 0; i < n; i++)
			{ 
			long n1 = (long)i;
			long n2 = (long)a.get(i);
			sum += 1L*n1*n2;
			
			//System.out.println(i+"\t"+a.get(i)+"\t"+a.get(i)*i+"\t"+sum);
			}
		double mean = (double)sum / (double)d;
		return mean;
	}

	static double variance(ArrayList<Long> a, int d, int n, double m)
	{
		//Compute sum squared differences with mean.
		double mean = m;
		double temp1 =0;
		double temp2 = 0;
		double temp3 = 0;
		double sqDiff = 0;
		for (int i = 0; i < n; i++) 
		{
			temp1 = i-mean;
			temp2 = Math.pow(temp1, 2);
			temp3 = a.get(i)*temp2;
			sqDiff += temp3;
		}
		return (double)sqDiff / d;
	}	

}

class Node {
	ReorderBufferEntry robEntry;
	int weight;
	
	int ASAPSchedule;
	int globalALAPSchedule;
	int localALAPSchedule;
	
	int localSlack;
	int globalSlack;
	int dynamicGlobalSlack; // temporary used during slack calculations
	int apportionedSlack;
	
	int ancestorLoads;
	int descendantLoads;
	int sumAncestorsDescendants;
	float delayImpact;
	boolean delayInduced;
	
	Node() {
		robEntry = new ReorderBufferEntry(0, null);
		robEntry.setInstruction(new Instruction());
		weight = -1;
		ASAPSchedule = -1;
		globalALAPSchedule = Integer.MAX_VALUE;
		localALAPSchedule = Integer.MAX_VALUE;
		localSlack = -1;
		globalSlack = -1;
		apportionedSlack = -1;
		sumAncestorsDescendants = Integer.MAX_VALUE;
		delayImpact = Float.MAX_VALUE;
		delayInduced = false;
		ancestorLoads = -1;
		descendantLoads = -1;
	}
}

class SlackCounters {
	//one object per encountered PC
	String operation;
	int numDynamicInstances;
	int localSlackCounts[];
	int globalSlackCounts[];
	int apportionedSlackCounts[];
	
	static int counterSize = 1000;
	
	public SlackCounters() {
		localSlackCounts = new int[counterSize];
		globalSlackCounts = new int[counterSize];
		apportionedSlackCounts = new int[counterSize];
	}
}
