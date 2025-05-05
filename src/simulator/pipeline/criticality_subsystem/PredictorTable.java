package pipeline.criticality_subsystem;

import java.util.Random;

import main.ArchitecturalComponent;

public class PredictorTable {

	CounterModel counterModel;
	int table[];
	int numEntries;
	int counterWidth;
	int counterThreshold;
	int maxCounterValue;
	int incrementby;
	int decrementby;
	Random randGenerator;
	int dependantCountTable[];
	
	public PredictorTable(CounterModel counterModel, int numEntries, int counterWidth, int counterThreshold, int incrementby, int decrementby)
	{
		this.counterModel = counterModel;
		if(counterModel == CounterModel.Probabilistic)
			randGenerator = new Random();
		this.numEntries = numEntries;
		this.counterWidth = counterWidth;
		this.counterThreshold = counterThreshold;
		this.maxCounterValue = (int)(Math.pow(2, counterWidth) - 1);
		this.incrementby=incrementby;
		this.decrementby=decrementby;
		table = new int[numEntries];
		if(counterModel == CounterModel.Samantika_2009)
			dependantCountTable = new int[numEntries];
	}
	
	public int getNumEntries() {
		return numEntries;
	}
	public int getCounterThreshold() {
		return counterThreshold;
	}
	
	public void train(long PC, boolean increment)
	{
		switch(counterModel)
		{
		case Fields :
		{
			if(increment)
			{
				if(table[(int)(PC%numEntries)] < maxCounterValue-incrementby)
					table[(int)(PC%numEntries)]+=incrementby;
				else
					table[(int)(PC%numEntries)] = maxCounterValue;
			}
			else
			{
				if(table[(int)(PC%numEntries)] > 0)
					table[(int)(PC%numEntries)]-=decrementby;
			}
			break;
		}
		
		
		case UpDown :
		{
			if(increment)
			{
				if(table[(int)(PC%numEntries)] < maxCounterValue)
					table[(int)(PC%numEntries)]++;
			}
			else
			{
				if(table[(int)(PC%numEntries)] > 0)
					table[(int)(PC%numEntries)]--;
			}
			break;
		}
		
		case Probabilistic:
		{
			int curCounterValue = table[(int)(PC%numEntries)];
			int rand = randGenerator.nextInt(1000);
			
			if(increment)
			{
				if(curCounterValue < maxCounterValue)
				{
					if(rand < 1000 * (maxCounterValue + 1 - curCounterValue)/(maxCounterValue+2))
						table[(int)(PC%numEntries)]++;
				}
			}
			else
			{
				if(curCounterValue > 0)
				{
					if(rand > 1000 * (maxCounterValue + 1 - curCounterValue)/(maxCounterValue+2))
						table[(int)(PC%numEntries)]--;
				}
			}
			break;
		}
		
		case Srinivasan_2001:
		{
			//int index = ((int)(PC%1024)) + (ArchitecturalComponent.getCore(0).getExecEngine().getBTB().getMostRecentNBitsOfGHR(2) << 10);
			int index = ((int)(PC%4096));
			if(increment)
			{
				if(table[index] < maxCounterValue)
					table[index]++;
			}
			else
			{
				if(table[index] > 0)
					table[index]--;
			}
			break;
		}
		default:
		{
			misc.Error.showErrorAndExit("train(long, boolean) not defined for CounterModel " + counterModel);
			break;
		}
		}
	}
	
	public void train(long PC, int value)
	{
		switch(counterModel)
		{		
		case Srinivasan_1998:
		{
			//int index = ((int)(PC%1024)) + (ArchitecturalComponent.getCore(0).getExecEngine().getBTB().getMostRecentNBitsOfGHR(2) << 10);
			int index = ((int)(PC%4096));
			table[index] = value;
			break;
		}
		case Samantika_2009:
		{
			int index = (int)(PC%1024);
			int curValue = dependantCountTable[index];
			if(((curValue - 2) >= value) || (curValue <= (value - 2)))
			{
				if(table[index] > 0)
					table[index]--;
			}
			else
			{
				if(table[index] < maxCounterValue)
					table[index]++;
			}
			dependantCountTable[index] = value;
			break;
		}
		default:
		{
			misc.Error.showErrorAndExit("train(long, int) not defined for CounterModel " + counterModel);
			break;
		}
		}
	}
	
	public int predict(long PC)
	{
		switch(counterModel)
		{
		case Fields:
		{
			if(table[(int)(PC%numEntries)] >= counterThreshold)
				return 1;
			else
				return 0;
		}
		
		case UpDown:
		{
			if(table[(int)(PC%numEntries)] >= counterThreshold)
				return 1;
			else
				return 0;
		}
		
		case Probabilistic:
		{
			return table[(int)(PC%numEntries)];
		}
		
		case Srinivasan_1998:
		{
			//int index = ((int)(PC%1024)) + (ArchitecturalComponent.getCore(0).getExecEngine().getBTB().getMostRecentNBitsOfGHR(2) << 10);
			int index = ((int)(PC%4096));
			return table[index];
		}
		
		case Srinivasan_2001:
		{
			//int index = ((int)(PC%1024)) + (ArchitecturalComponent.getCore(0).getExecEngine().getBTB().getMostRecentNBitsOfGHR(2) << 10);
			int index = ((int)(PC%4096));
			if(table[index] >= counterThreshold)
				return 1;
			else
				return 0;
		}
		
		case Samantika_2009:
		{
			int index = ((int)(PC%1024));
			if(table[index] >= counterThreshold)
			{
				if(dependantCountTable[index] >= 4)
					return 1;
				else
					return 0;
			}
			else
				return 1;
		}
		}
		
		return -1;
	}
}

