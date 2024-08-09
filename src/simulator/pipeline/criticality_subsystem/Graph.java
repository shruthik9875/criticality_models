package pipeline.criticality_subsystem;

import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Map.Entry;



import config.SimulationConfig;

import generic.Core;
import generic.Instruction;
import generic.OperationType;
import generic.OperandType;
import generic.Operand;
import pipeline.outoforder.IWEntry;
import pipeline.outoforder.OutOrderExecutionEngine;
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
	ArrayList<Integer> SlackCounts = new ArrayList<Integer>();
	ArrayList<Double> weightedVMR = new ArrayList<Double>();//based on dynamic instances
	ArrayList<Integer> pcDynamicInstances = new ArrayList<Integer>();
	HashMap<Long, SlackCounters> slackCountsForDump;
	int slideCount;
	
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
	}
	
	public void slideWindow()
	{
		if(containingCore.getCoreConfig().graphSnapshot)
		{
			slideCount++;
			if(slideCount == 10)/*134000/*25000*/ //roughly 30M instructions when window size is 448
			{
				graphSnapshot();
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
		}
	}
	
	public void insert(ReorderBufferEntry newEntry)
	{
		
		nodes[insertCounter].robEntry.copy(newEntry);
		
		OperationType op = nodes[insertCounter].robEntry.getInstruction().getOperationType();
		
		if(graphModel == GraphModel.DDG || graphModel == GraphModel.DDG_CD)
			nodes[insertCounter].weight = 1;
		
		if(graphModel == GraphModel.base_RISC_MemModel_cacheModel_CD_FU)
		{
			nodes[insertCounter].weight = (int)((nodes[insertCounter].robEntry.executionCompleteTime - nodes[insertCounter].robEntry.operandAvailableTime)/coreStepSize);
		}
		
		if(graphModel == GraphModel.base_RISC || graphModel == GraphModel.base_RISC_MemModel || graphModel == GraphModel.base_RISC_MemModel_PBP
				|| graphModel == GraphModel.base_RISC_MemModel_PBP_cacheModel || graphModel == GraphModel.base_RISC_MemModel_CacheModel_CD)
		{
			switch(op)
			{
			case integerALU:
			{
				nodes[insertCounter].weight = 1;
			}
			case integerMul:
			{
				nodes[insertCounter].weight = 4;
			}
			case integerDiv:
			{
				nodes[insertCounter].weight = 50;
			}
			case floatALU:
			{
				nodes[insertCounter].weight = 3;
			}
			case floatMul:
			{
				nodes[insertCounter].weight = 5;
			}
			case floatDiv:
			{
				nodes[insertCounter].weight = 14;
			}
			case integerVectorALU:
			{
				nodes[insertCounter].weight = 1;
			}
			case integerVectorMul:
			{
				nodes[insertCounter].weight = 5;
			}
			case floatVectorALU:
			{
				nodes[insertCounter].weight = 1;
			}
			case floatVectorMul:
			{
				nodes[insertCounter].weight = 5;
			}
			case FMA:
			{
				nodes[insertCounter].weight = 4;
			}
			case AES:
			{
				nodes[insertCounter].weight = 4;
			}
			case vectorString:
			{
				nodes[insertCounter].weight = 9;
			}
			case bitScan:
			{
				nodes[insertCounter].weight = 3;
			}
			case vectorShuffle:
			{
				nodes[insertCounter].weight = 1;
			}
			case LEA:
			{
				nodes[insertCounter].weight = 3;
			}
			case loadAGU:
			{
				nodes[insertCounter].weight = 1;
			}
			case storeAGU:
			{
				nodes[insertCounter].weight = 1;
			}
			case store:
			{
				nodes[insertCounter].weight = 1;
			}
			} 	    		    	
		}
		
		if(graphModel == GraphModel.base_RISC || graphModel == GraphModel.base_RISC_MemModel)
		{
			switch(op)
			{
			case branch:
			{
				nodes[insertCounter].weight = 1;//1node weight+3edge weight//no branch prediction
			}
			case load:
			{
				nodes[insertCounter].weight = 6;// 1+5
			}
			} 	    		    	
		}
		if(graphModel == GraphModel.base_RISC_MemModel_PBP)
		{
			switch(op)
			{
			case branch:
			{
				nodes[insertCounter].weight = 1;//1node weight & no edge.//perfect branch prediction
			}
			case load:
			{
				nodes[insertCounter].weight = 6;// 1+5
			}
			} 	    		    	
		}
		if(graphModel == GraphModel.base_RISC_MemModel_PBP_cacheModel)
		{
			switch(op)
			{
			case branch:
			{
				nodes[insertCounter].weight = 1;//perfect branch prediction
			}
			case load:
			{
				nodes[insertCounter].weight = (int)((nodes[insertCounter].robEntry.executionCompleteTime - nodes[insertCounter].robEntry.issueTime)/coreStepSize);//load latency from the simulator
			}
			} 	    		    	
	    }
		if(graphModel == GraphModel.base_RISC_MemModel_CacheModel_CD)
		{
			switch(op)
			{
			case branch:
			{
				nodes[insertCounter].weight = (int)((nodes[insertCounter].robEntry.executionCompleteTime - nodes[insertCounter].robEntry.issueTime)/coreStepSize);
			}
			case load:
			{
				nodes[insertCounter].weight = (int)((nodes[insertCounter].robEntry.executionCompleteTime - nodes[insertCounter].robEntry.issueTime)/coreStepSize);//load latency from the simulator
			}
			} 	    		    	
	    }
	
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
					if(nodes[i].robEntry.isMispredictedBranch)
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
			
			case DDG:
			case DDG_CD:
			case base_RISC:
			case base_RISC_MemModel:
			case base_RISC_MemModel_PBP:
			case base_RISC_MemModel_PBP_cacheModel:
			case base_RISC_MemModel_CacheModel_CD:
			case base_RISC_MemModel_cacheModel_CD_FU:
			{
				//data dependency
				for(int i = 0; i < insertCounter; i = i + 1)
				{
					ReorderBufferEntry source = nodes[i].robEntry;
					for(int j = i + 1; j < insertCounter; j = j + 1)
					{
						ReorderBufferEntry dest = nodes[j].robEntry;
						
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
						
					}
				}
				
				//control dependency
				
				if(graphModel == GraphModel.base_RISC_MemModel_cacheModel_CD_FU || graphModel == GraphModel.base_RISC_MemModel_CacheModel_CD)
				{
				for(int i = 0; i < insertCounter-1; i++)
				{
					if(nodes[i].robEntry.isMispredictedBranch)
					{
						edges[i][i+1] = 3;//as per Fields paper.
					}
				}
				}
				if(graphModel == GraphModel.DDG_CD ||graphModel == GraphModel.base_RISC || graphModel == GraphModel.base_RISC_MemModel)
				{
				for(int i = 0; i < insertCounter-1; i++)
				{
					if(nodes[i].robEntry.getInstruction().getOperationType()==OperationType.branch)
					{
						edges[i][i+1] = 3;//as per Fields paper.
					}
				}
				}
				
				
				//total store order
				if( graphModel == GraphModel.base_RISC_MemModel || graphModel == GraphModel.base_RISC_MemModel_PBP 
						|| graphModel == GraphModel.base_RISC_MemModel_PBP_cacheModel || graphModel == GraphModel.base_RISC_MemModel_CacheModel_CD || graphModel == GraphModel.base_RISC_MemModel_cacheModel_CD_FU)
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
				if(graphModel == GraphModel.base_RISC_MemModel || graphModel == GraphModel.base_RISC_MemModel_PBP || graphModel == GraphModel.base_RISC_MemModel_PBP_cacheModel 
						|| graphModel == GraphModel.base_RISC_MemModel_CacheModel_CD || graphModel == GraphModel.base_RISC_MemModel_cacheModel_CD_FU)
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
					counter.globalSlackCounts[nodes[i].globalSlack]++;
				else
					counter.globalSlackCounts[SlackCounters.counterSize-1]++;
				if(nodes[i].localSlack < SlackCounters.counterSize)
					counter.localSlackCounts[nodes[i].localSlack]++;
				else
					counter.localSlackCounts[SlackCounters.counterSize-1]++;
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
				numLoads_total++;
				
				boolean isActuallyCritical = ((OutOrderExecutionEngine)containingCore.getExecEngine()).criticalitySubsystem.isCritical(nodes[i].globalSlack);
				boolean isPredictedCritical = ((OutOrderExecutionEngine)containingCore.getExecEngine()).criticalitySubsystem.criticalityPredictorTable.predict(nodes[i].robEntry.getInstruction().getCISCProgramCounter())==1?true:false;//((OutOrderExecutionEngine)containingCore.getExecEngine()).criticalitySubsystem.isCritical(((OutOrderExecutionEngine)containingCore.getExecEngine()).criticalitySubsystem.predictGlobalSlack(nodes[i].robEntry.getInstruction().getCISCProgramCounter()));
				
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
					graphSnapshot();
					
				}
				
			}
		}
		
		for(int i = startIndex; i < windowSize-1; i = i + increment)
		{
			if(nodes[i].globalSlack < nodes[i].localSlack)
			{
				System.out.println("sanity check 2");
				graphSnapshot();
			}
		}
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
		
		case Adaptive: /*TODO*/return;
		}
	}
	
	int numLoadsInMaxLoadOutgoingPath(int nodeIndex)
	{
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
		
		if(nodes[nodeIndex].robEntry.getInstruction().getOperationType() == OperationType.load)
		{
			numLoads += 1;
		}
		
		return numLoads;
	}
	
	int numLoadsInMaxLoadIncomingPath(int nodeIndex)
	{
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
		
		if(nodes[nodeIndex].robEntry.getInstruction().getOperationType() == OperationType.load)
		{
			numLoads += 1;
		}
		
		return numLoads;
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
	
	public void graphSnapshot()
	{
		StringBuilder graphfilename = new StringBuilder();
		graphfilename.append(SimulationConfig.outputFileName);
		graphfilename.append("_graph.gv");
		
		int s = startIndex;
		if(graphModel == GraphModel.Fields)
			s = s - 1;
		
		try {
			FileWriter f = new FileWriter(graphfilename.toString());
			
			f.write("digraph criticality_graph {\n");
			
			for(int i = s; i < endIndex; i++)
			{
				for(int j = s; j < endIndex; j++)
				{
					if(edges[i][j] > -1)
					{
						f.write(String.valueOf(i));
						f.write(" -> ");
						f.write(String.valueOf(j));
						f.write(" [label=\"" + String.valueOf(edges[i][j]) + "\"");
						if(nodes[i].globalSlack == 0 && nodes[j].globalSlack == 0)
						{
							f.write(" ,style=bold, color=red");
						}
						f.write("];\n");
					}
				}
			}
			
			for(int i = s; i < endIndex; i++)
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
				f.write("; ");
//				f.write(String.valueOf(nodes[i].ASAPSchedule));
//				f.write(" ");
//				f.write(String.valueOf(nodes[i].globalALAPSchedule));
//				f.write(" ");
//				f.write(String.valueOf(nodes[i].localALAPSchedule));
//				f.write(" ");
				f.write(String.valueOf(nodes[i].globalSlack));
				f.write(" ");
				f.write(String.valueOf(nodes[i].localSlack));
				f.write(" ");
				f.write(String.valueOf(nodes[i].apportionedSlack));
				f.write("\"");
				if(nodes[i].globalSlack == 0)
					f.write(" shape=box ");
				if(i%3 == 0 && graphModel == GraphModel.Fields)
					f.write(" color=yellow");
				if(i%3 == 1 && graphModel == GraphModel.Fields)
					f.write(" color=green");
				f.write("];\n");
			}
			
			f.write("}\n");
			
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
		        	SlackCounts.add(counters.globalSlackCounts[i]);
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
	
	
	static double mean (ArrayList<Integer> a,int d, int n)
	{
		// Compute mean (average of elements)
		int sum = 0;

		for (int i = 0; i < n; i++)
			sum += a.get(i)*i;
		double mean = (double)sum / (double)d;
		return mean;
	}

	static double variance(ArrayList<Integer> a, int d, int n, double m)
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
	int apportionedSlack;
	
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
