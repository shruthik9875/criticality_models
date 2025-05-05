package pipeline.criticality_subsystem;

import generic.Core;
import generic.OperationType;
//Aman
import config.SystemConfig;
import pipeline.outoforder.RenameLogic;

public class CriticalitySubsystem {
	
	Core containingCore;
	public Graph graph;
	public PredictorTable[] localSlackPredictorTable;
	public PredictorTable[] globalSlackPredictorTable;
	public PredictorTable[] apportionedSlackPredictorTable;
	public PredictorTable pcPredictorTable;
	public static PredictorTable datalinePredictorTable;
	
	public CriticalitySubsystem(Core containingCore)
	{
		this.containingCore = containingCore;
		this.graph = new Graph(containingCore.getCoreConfig().graphModel,
				containingCore.getCoreConfig().windowSize,
				containingCore);
		
		if(containingCore.getCoreConfig().graphModel == GraphModel.Srinivasan_1998_2
				|| containingCore.getCoreConfig().graphModel == GraphModel.Srinivasan_1998_3)
		{
			containingCore.getCoreConfig().counterModel = CounterModel.Srinivasan_1998;
			containingCore.getCoreConfig().numEntriesPredictorTable = 4096;
			containingCore.getCoreConfig().counterWidth = -1;
			containingCore.getCoreConfig().counterThreshold = -1;
			containingCore.getCoreConfig().incrementby = -1;
			containingCore.getCoreConfig().decrementby = -1;
		}
			
		if(containingCore.getCoreConfig().graphModel == GraphModel.Srinivasan_2001)
		{
			containingCore.getCoreConfig().counterModel = CounterModel.Srinivasan_2001;
			containingCore.getCoreConfig().numEntriesPredictorTable = 4096;
			containingCore.getCoreConfig().counterWidth = 2;
			containingCore.getCoreConfig().counterThreshold = 2;
			containingCore.getCoreConfig().incrementby = 1;
			containingCore.getCoreConfig().decrementby = 1;
		}
		
		if(containingCore.getCoreConfig().graphModel == GraphModel.Tune_2001_1
				|| containingCore.getCoreConfig().graphModel == GraphModel.Tune_2001_2
				|| containingCore.getCoreConfig().graphModel == GraphModel.Tune_2001_3
				|| containingCore.getCoreConfig().graphModel == GraphModel.Tune_2001_4
				|| containingCore.getCoreConfig().graphModel == GraphModel.Tune_2001_5
				|| containingCore.getCoreConfig().graphModel == GraphModel.Fisk_1999_1
				|| containingCore.getCoreConfig().graphModel == GraphModel.Fisk_1999_2)
		{
			containingCore.getCoreConfig().counterModel = CounterModel.Fields;
			containingCore.getCoreConfig().numEntriesPredictorTable = 16384;
			containingCore.getCoreConfig().counterWidth = 6;
			containingCore.getCoreConfig().counterThreshold = 8;
			containingCore.getCoreConfig().incrementby = 8;
			containingCore.getCoreConfig().decrementby = 1;
		}
		
		if(containingCore.getCoreConfig().graphModel == GraphModel.Samantika_2009)
		{
			containingCore.getCoreConfig().counterModel = CounterModel.Samantika_2009;
			containingCore.getCoreConfig().numEntriesPredictorTable = 1024;
			containingCore.getCoreConfig().counterWidth = 2;
			containingCore.getCoreConfig().counterThreshold = 2;
			containingCore.getCoreConfig().incrementby = 1;
			containingCore.getCoreConfig().decrementby = 1;
		}
		
		this.localSlackPredictorTable = new PredictorTable[250]; //localSlackPredictorTable[i] tells us if a particular PC has a local slack >= i
		this.globalSlackPredictorTable = new PredictorTable[250];
		this.apportionedSlackPredictorTable = new PredictorTable[250];
		this.pcPredictorTable = new PredictorTable(containingCore.getCoreConfig().counterModel,
				containingCore.getCoreConfig().numEntriesPredictorTable,
				containingCore.getCoreConfig().counterWidth,
				containingCore.getCoreConfig().counterThreshold,
				containingCore.getCoreConfig().incrementby,
				containingCore.getCoreConfig().decrementby);
		this.datalinePredictorTable = new PredictorTable(containingCore.getCoreConfig().counterModel,
				containingCore.getCoreConfig().numEntriesPredictorTable,
				containingCore.getCoreConfig().counterWidth,
				containingCore.getCoreConfig().counterThreshold,
				containingCore.getCoreConfig().incrementby,
				containingCore.getCoreConfig().decrementby);
		
		
		for(int i = 0; i < 250; i++)
		{
			this.localSlackPredictorTable[i] = new PredictorTable(containingCore.getCoreConfig().counterModel,
					containingCore.getCoreConfig().numEntriesPredictorTable,
					containingCore.getCoreConfig().counterWidth,
					containingCore.getCoreConfig().counterThreshold,
					containingCore.getCoreConfig().incrementby,
					containingCore.getCoreConfig().decrementby);
			
			this.globalSlackPredictorTable[i] = new PredictorTable(containingCore.getCoreConfig().counterModel,
					containingCore.getCoreConfig().numEntriesPredictorTable,
					containingCore.getCoreConfig().counterWidth,
					containingCore.getCoreConfig().counterThreshold,
					containingCore.getCoreConfig().incrementby,
					containingCore.getCoreConfig().decrementby);
			
			this.apportionedSlackPredictorTable[i] = new PredictorTable(containingCore.getCoreConfig().counterModel,
					containingCore.getCoreConfig().numEntriesPredictorTable,
					containingCore.getCoreConfig().counterWidth,
					containingCore.getCoreConfig().counterThreshold,
					containingCore.getCoreConfig().incrementby,
					containingCore.getCoreConfig().decrementby);
			
		}
	}
	
	public void clear(int numEntries) 
	{
		{
			
			for(int i = 0; i < 250; i++) 
			{
				for(int j = 0; j < numEntries; j++) 
				{
					if(this.localSlackPredictorTable[i].table[j]<this.localSlackPredictorTable[i].getCounterThreshold()) 
					{
						this.localSlackPredictorTable[i].table[j]=0;
					}
					if(this.globalSlackPredictorTable[i].table[j]<this.globalSlackPredictorTable[i].getCounterThreshold()) 
					{
						this.globalSlackPredictorTable[i].table[j]=0;
					}
					if(this.apportionedSlackPredictorTable[i].table[j]<this.apportionedSlackPredictorTable[i].getCounterThreshold()) 
					{
						this.apportionedSlackPredictorTable[i].table[j]=0;
					}
				}
			
			}
			for(int j = 0; j < numEntries; j++) 
			{
				if(this.pcPredictorTable.table[j]<this.pcPredictorTable.getCounterThreshold()) 
				{
					this.pcPredictorTable.table[j]=0;
				}
				if(this.datalinePredictorTable.table[j]<this.datalinePredictorTable.getCounterThreshold()) 
				{
					this.datalinePredictorTable.table[j]=0;
				}
			}
//			for(int i = 0; i < 250; i++) {
//				System.out.println("\n clearing table ");
//				for(int j = 0; j < numEntries; j++)
//					System.out.println("\t"+this.localSlackPredictorTable[i].table[j]);
//				
//			}
		}
	}
	
	public void train()
	{
		for(int i = graph.startIndex; i < graph.endIndex; i = i + graph.increment)
		{
			long PC = graph.nodes[i].robEntry.getInstruction().getCISCProgramCounter();
			
			int localSlack = graph.nodes[i].localSlack;
			for(int j = 0; j < 250; j++)
			{
				if(localSlack >= j)
				{
					if(localSlackPredictorTable[j] != null)
					{
						localSlackPredictorTable[j].train(PC, true);
					}
				}
				else
				{
					if(localSlackPredictorTable[j] != null)
					{
						localSlackPredictorTable[j].train(PC, false);
					}
				}
			}
			
			int globalSlack = graph.nodes[i].globalSlack;
			for(int j = 0; j < 250; j++)
			{
				if(globalSlack >= j)
				{
					if(globalSlackPredictorTable[j] != null)
					{
						globalSlackPredictorTable[j].train(PC, true);
					}
				}
				else
				{
					if(globalSlackPredictorTable[j] != null)
					{
						globalSlackPredictorTable[j].train(PC, false);
					}
				}
			}
			
			int apportionedSlack = graph.nodes[i].apportionedSlack;
			for(int j = 0; j < 250; j++)
			{
				if(apportionedSlack >= j)
				{
					if(apportionedSlackPredictorTable[j] != null)
					{
						apportionedSlackPredictorTable[j].train(PC, true);
					}
				}
				else
				{
					if(apportionedSlackPredictorTable[j] != null)
					{
						apportionedSlackPredictorTable[j].train(PC, false);
					}
				}
			}
		}
		
		for(int i = graph.startIndex; i < graph.endIndex; i = i + graph.increment)
		{
			if(graph.nodes[i].robEntry.getInstruction().getOperationType() == OperationType.load)
			{
				long PC = graph.nodes[i].robEntry.getInstruction().getCISCProgramCounter();
				if((containingCore.getCoreConfig().apportioningStrategy == ApportioningStrategy.None && isCritical(graph.nodes[i].globalSlack))
						|| (containingCore.getCoreConfig().apportioningStrategy == ApportioningStrategy.OracleExperiment && graph.nodes[i].delayInduced == false))
				{
					pcPredictorTable.train(PC, true);
					datalinePredictorTable.train(
							containingCore.getExecEngine().getCoreMemorySystem().getL1Cache().getLineAddress(graph.nodes[i].robEntry.getInstruction().getSourceOperand1MemValue()), true);
				}
				else
				{
					pcPredictorTable.train(PC, false);
					datalinePredictorTable.train(
							containingCore.getExecEngine().getCoreMemorySystem().getL1Cache().getLineAddress(graph.nodes[i].robEntry.getInstruction().getSourceOperand1MemValue()), false);
				}
			}
		if(config.CoreConfig.graphModel == GraphModel.Eric_ALOLD || config.CoreConfig.graphModel == GraphModel.Eric_QOLD)
			{
				if(graph.nodes[i].robEntry.getInstruction().getOperationType() == OperationType.load)
				{
					long PC = graph.nodes[i].robEntry.getInstruction().getCISCProgramCounter();
					int CPbitState = graph.nodes[i].robEntry.getCPbit();
					if(CPbitState == 1)
					{
						pcPredictorTable.train(PC, true);
					}
					else
					{
						pcPredictorTable.train(PC, false);
					}
				}
			}
		if(config.CoreConfig.graphModel == GraphModel.Simanthika_directConsumers)
		{
			if(graph.nodes[i].robEntry.getInstruction().getOperationType() == OperationType.load)
			{
				long PC = graph.nodes[i].robEntry.getInstruction().getCISCProgramCounter();
				long Snum = graph.nodes[i].robEntry.getInstruction().getSerialNo();
				boolean dependantsGreaterThanThreshold = false;
				dependantsGreaterThanThreshold = RenameLogic.LoadCheck(Snum, false, true);
				if(dependantsGreaterThanThreshold==true)
				{
					pcPredictorTable.train(PC, true);
				}
				else
				{
					pcPredictorTable.train(PC, false);
				}
			}
		}
		}
	}
	
	//returns the predicted slack
	public int predictLocalSlack(long PC)
	{
		int predictedSlack = 0;
		for(int i = 0; i < 250; i++)
		{
			if(localSlackPredictorTable[i] != null)
			{
				if(localSlackPredictorTable[i].predict(PC) == 0)
				{
					return predictedSlack;
				}
				predictedSlack = i;
			}
		}
		return 0;
	}
	
	//returns the predicted slack
	public int predictGlobalSlack(long PC)
	{
		int predictedSlack = 0;
		for(int i = 0; i < 250; i++)
		{
			if(globalSlackPredictorTable[i] != null)
			{
				if(globalSlackPredictorTable[i].predict(PC) == 0)
				{
					return predictedSlack;
				}
				predictedSlack = i;
			}
		}
		
		return 0;
	}
	
	//returns the predicted slack
	public int predictApportionedSlack(long PC)
	{
		int predictedSlack = 0;
		for(int i = 0; i < 250; i++)
		{
			if(apportionedSlackPredictorTable[i] != null)
			{
				if(apportionedSlackPredictorTable[i].predict(PC) == 0)
				{
					return predictedSlack;
				}
				predictedSlack = i;
			}
		}
		return 0;
	}
	
	public boolean isCritical(int slack)
	{
		return (slack <= containingCore.getCoreConfig().slackThresholdForCriticality);
	}

}
